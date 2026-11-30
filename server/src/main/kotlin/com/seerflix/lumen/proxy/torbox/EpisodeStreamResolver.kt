package com.seerflix.lumen.proxy.torbox

import com.seerflix.lumen.proxy.release.Container
import com.seerflix.lumen.proxy.release.EpisodeMatcher
import com.seerflix.lumen.proxy.release.ReleaseInfo
import com.seerflix.lumen.proxy.release.ReleaseParser
import com.seerflix.lumen.proxy.release.VideoCodec
import com.seerflix.lumen.proxy.sources.TorrentCandidate
import com.seerflix.lumen.proxy.sources.TorrentSource
import com.seerflix.lumen.proxy.sources.magnetFor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

@Serializable
data class EpisodeStream(
    /** Direct TorBox CDN URL (no API key in it). */
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val releaseName: String,
    val infoHash: String,
    val torrentId: Int,
    val fileId: Int,
    val resolution: Int?,
    val videoCodec: VideoCodec,
    val is10Bit: Boolean,
    val audio: String?,
    val container: Container,
    /** True when the account already had this torrent (no new add). */
    val reusedExisting: Boolean
)

sealed interface ResolveOutcome {
    data class Found(val stream: EpisodeStream) : ResolveOutcome
    /** No source returned any release for the episode. */
    data object NoReleases : ResolveOutcome
    /** Releases exist, but none is a cached 1080p file within limits. */
    data class NotCached(val candidatesChecked: Int) : ResolveOutcome
}

data class ClientCaps(
    /** The player can decode HEVC (x265) in hardware. */
    val hevc: Boolean = false
)

class EpisodeStreamResolver(
    private val torBox: TorBoxClient,
    private val sources: List<TorrentSource>,
    private val maxFileBytes: Long,
    private val targetResolution: Int = 1080,
    private val maxCandidates: Int = 60
) {
    private val log = LoggerFactory.getLogger(EpisodeStreamResolver::class.java)

    private data class Choice(
        val hash: String,
        val releaseName: String,
        val fileName: String,
        val fileSize: Long,
        val info: ReleaseInfo,
        val sourceRank: Int
    )

    suspend fun resolve(
        imdbId: String,
        season: Int,
        episode: Int,
        caps: ClientCaps = ClientCaps(),
        userIp: String? = null
    ): ResolveOutcome = coroutineScope {
        // Sources and the account list are independent: fetch them together.
        val accountDeferred = async { torBox.myList() }
        val candidates = sources
            .map { src -> async { src.findEpisode(imdbId, season, episode) } }
            .flatMap { it.await() }
            .distinctBy { it.infoHash }
        if (candidates.isEmpty()) {
            accountDeferred.cancel()
            return@coroutineScope ResolveOutcome.NoReleases
        }

        // Pre-filter on the release text so the cache check only asks about plausible 1080p hits.
        val plausible = candidates.filter { c -> acceptableRelease(ReleaseParser.parse(c.title)) }
            .filter { c -> c.sizeBytes == null || c.sizeBytes <= maxFileBytes * SEASON_PACK_FACTOR }
            .take(maxCandidates)
        if (plausible.isEmpty()) {
            accountDeferred.cancel()
            return@coroutineScope ResolveOutcome.NotCached(0)
        }
        val order = plausible.withIndex().associate { (i, c) -> c.infoHash to i }
        val byHash = plausible.associateBy { it.infoHash }

        val cached = plausible.map { it.infoHash }.chunked(CHECK_CHUNK).flatMap { torBox.checkCached(it) }
        val choices = cached.mapNotNull { rel -> pickFile(rel, byHash[rel.hash], season, episode, order[rel.hash] ?: Int.MAX_VALUE) }
            .sortedWith(rankComparator(caps))
        log.info(
            "{} S{}E{}: {} releases, {} plausible, {} cached, {} usable",
            imdbId, season, episode, candidates.size, plausible.size, cached.size, choices.size
        )
        if (choices.isEmpty()) {
            accountDeferred.cancel()
            return@coroutineScope ResolveOutcome.NotCached(plausible.size)
        }

        val account = accountDeferred.await()
        for (choice in choices.take(MAX_ADD_ATTEMPTS)) {
            val existing = account.firstOrNull { it.hash.equals(choice.hash, ignoreCase = true) }
            val torrentId = existing?.id ?: when (val r = torBox.createCachedOnly(magnetFor(choice.hash, choice.releaseName), choice.releaseName)) {
                is CreateResult.Added -> r.torrentId
                is CreateResult.Refused -> {
                    log.info("TorBox refused {} ({}: {}), trying next", choice.hash, r.error, r.message)
                    continue
                }
            }
            val file = findEpisodeFile(torrentId, existing, season, episode, choice.releaseName) ?: continue
            if (file.sizeBytes > maxFileBytes) continue
            val url = torBox.requestDownloadUrl(torrentId, file.id, userIp)
            val info = ReleaseParser.parse("${choice.releaseName} ${file.name}")
            return@coroutineScope ResolveOutcome.Found(
                EpisodeStream(
                    url = url,
                    fileName = file.name.substringAfterLast('/'),
                    sizeBytes = file.sizeBytes,
                    releaseName = choice.releaseName,
                    infoHash = choice.hash,
                    torrentId = torrentId,
                    fileId = file.id,
                    resolution = info.resolution ?: choice.info.resolution,
                    videoCodec = choice.info.codec,
                    is10Bit = choice.info.is10Bit,
                    audio = choice.info.audio,
                    container = ReleaseParser.containerOf(file.name),
                    reusedExisting = existing != null
                )
            )
        }
        ResolveOutcome.NotCached(plausible.size)
    }

    /** 1080p only: no 2160p/4K, no REMUX, no disc images, no cams. Unlabelled releases are kept. */
    private fun acceptableRelease(info: ReleaseInfo): Boolean =
        (info.resolution == null || info.resolution == targetResolution) &&
            !info.isRemux && !info.isDiscImage && !info.isLowQualitySource

    private fun pickFile(rel: CachedRelease, candidate: TorrentCandidate?, season: Int, episode: Int, sourceRank: Int): Choice? {
        val releaseName = rel.name.ifBlank { candidate?.title?.substringBefore(" | ").orEmpty() }
        val files = rel.files.map { EpisodeMatcher.FileRef(null, it.name, it.sizeBytes) }
        val file = EpisodeMatcher.match(files, season, episode, releaseName) ?: return null
        if (file.sizeBytes > maxFileBytes) return null
        // Judge on release + file (+ the source's text, which may carry the 1080p tag).
        val info = ReleaseParser.parse("$releaseName ${file.path} ${candidate?.title.orEmpty()}")
        if (info.resolution != targetResolution || !acceptableRelease(info)) return null
        return Choice(rel.hash, releaseName, file.path, file.sizeBytes, info, sourceRank)
    }

    private fun rankComparator(caps: ClientCaps): Comparator<Choice> =
        compareBy<Choice> { codecRank(it.info, caps) }
            .thenBy { containerRank(ReleaseParser.containerOf(it.fileName)) }
            .thenBy { audioRank(it.info.audio) }
            .thenBy { it.sourceRank }

    /** H.264 first; HEVC/AV1/10-bit later unless the client can decode them. */
    private fun codecRank(info: ReleaseInfo, caps: ClientCaps): Int {
        val base = when (info.codec) {
            VideoCodec.H264 -> 0
            VideoCodec.UNKNOWN -> 1
            VideoCodec.HEVC -> if (caps.hevc) 0 else 2
            VideoCodec.AV1 -> 3
        }
        return base + if (info.is10Bit && !caps.hevc) 2 else 0
    }

    private fun containerRank(c: Container) = when (c) {
        Container.MP4 -> 0
        Container.MKV -> 1
        Container.OTHER -> 2
    }

    /** AAC / Dolby Digital play everywhere; DTS / TrueHD need passthrough or software decoding. */
    private fun audioRank(audio: String?) = when (audio) {
        "aac", null -> 0
        "eac3", "ac3", "opus" -> 1
        "flac" -> 2
        else -> 3
    }

    private suspend fun findEpisodeFile(
        torrentId: Int,
        existing: TorBoxTorrent?,
        season: Int,
        episode: Int,
        releaseName: String
    ): TorBoxFile? {
        // A cached torrent shows its files right away, but give a just-added one a moment.
        var torrent = existing?.takeIf { it.files.isNotEmpty() }
        var attempt = 0
        while (torrent == null && attempt < FILE_LIST_ATTEMPTS) {
            if (attempt > 0) delay(FILE_LIST_RETRY_MS)
            torrent = torBox.myList(torrentId).firstOrNull { it.id == torrentId }?.takeIf { it.files.isNotEmpty() }
            attempt++
        }
        torrent ?: return null
        val refs = torrent.files.map { EpisodeMatcher.FileRef(it.id, it.name, it.sizeBytes) }
        val match = EpisodeMatcher.match(refs, season, episode, torrent.name.ifBlank { releaseName }) ?: return null
        return torrent.files.firstOrNull { it.id == match.id }
    }

    companion object {
        private const val CHECK_CHUNK = 50
        private const val MAX_ADD_ATTEMPTS = 4
        private const val FILE_LIST_ATTEMPTS = 3
        private const val FILE_LIST_RETRY_MS = 1_000L
        /** Season packs are bigger than one episode; the per-file limit is checked on the file. */
        private const val SEASON_PACK_FACTOR = 40
    }
}
