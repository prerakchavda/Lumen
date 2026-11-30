package com.seerflix.lumen.proxy.release

/**
 * Finds the file for one episode inside a torrent's file list. Handles single-episode torrents,
 * season packs (S01E02 / 1x02 per file), multi-episode files (S01E01E02, S01E01-E03) and packs laid
 * out as "Season 1/02 - Title.mkv".
 */
object EpisodeMatcher {
    data class FileRef(val id: Int?, val path: String, val sizeBytes: Long)

    // S01E02, S1E2, S01E01E02, S01E01-E03, S01E01-03, S01 E02
    // The tail only takes "E03" / "-E03" / "-03" so "S01E02-720p" isn't read as episodes 2..720.
    private val SXXEXX = Regex("""(?i)(?<![a-z0-9])s(\d{1,2})[ ._-]?e(\d{1,3})((?:-?e\d{1,3}|-\d{1,3}(?![0-9a-z]))*)(?!\d)""")
    // 1x02, 01x02
    private val NXNN = Regex("""(?i)(?<![a-z0-9])(\d{1,2})x(\d{2,3})(?![0-9])""")
    private val SEASON_DIR = Regex("""(?i)(?<![a-z0-9])(?:season[ ._-]?|s)(\d{1,2})(?![0-9e])""")
    private val BARE_EPISODE = Regex("""(?i)(?:^|[ ._\-\[(])(?:e|ep|episode[ ._-]?)?(\d{1,3})(?=[ ._\-\])]|$)""")

    /** Episodes a name covers in [season], or empty when it names no episode of that season. */
    fun episodesIn(name: String, season: Int): Set<Int> {
        SXXEXX.findAll(name).forEach { m ->
            if (m.groupValues[1].toInt() != season) return@forEach
            val first = m.groupValues[2].toInt()
            val tail = m.groupValues[3]
            if (tail.isBlank()) return setOf(first)
            val more = Regex("""\d{1,3}""").findAll(tail).map { it.value.toInt() }.toList()
            if (more.isEmpty()) return setOf(first)
            // "-E03" / "-03" is a range; "E02E03" lists episodes.
            val isRange = tail.startsWith("-")
            return if (isRange && more.size == 1 && more[0] > first && more[0] - first <= 30) {
                (first..more[0]).toSet()
            } else {
                (listOf(first) + more).filter { it in 1..999 }.toSet()
            }
        }
        NXNN.findAll(name).forEach { m ->
            if (m.groupValues[1].toInt() == season) return setOf(m.groupValues[2].toInt())
        }
        return emptySet()
    }

    /**
     * Picks the video file for [season]/[episode] among [files], or null.
     * [releaseName] is the torrent's own name, used when files carry no episode number.
     */
    fun match(files: List<FileRef>, season: Int, episode: Int, releaseName: String = ""): FileRef? {
        val videos = files.filter { ReleaseParser.isVideoFile(it.path) }
        if (videos.isEmpty()) return null

        // 1) Explicit SxxExx / NxNN in the file name, then in the full path.
        val byName = videos.filter { episode in episodesIn(it.path.substringAfterLast('/'), season) }
        if (byName.isNotEmpty()) return byName.preferSingleEpisode(season)
        val byPath = videos.filter { episode in episodesIn(it.path, season) }
        if (byPath.isNotEmpty()) return byPath.preferSingleEpisode(season)

        // If any file names episodes explicitly, the pack simply doesn't have this one.
        if (videos.any { episodesIn(it.path, season).isNotEmpty() }) return null

        // 2) Single-episode torrent: one real video file and the release itself names the episode.
        if (videos.size == 1) {
            val releaseEps = episodesIn(releaseName, season)
            return if (releaseEps.isEmpty() || episode in releaseEps) videos.first() else null
        }

        // 3) "Season 1/02 - Title.mkv" style packs: the season comes from a folder or the release
        // name, the episode from a bare number at the start of the file name.
        val seasonKnown = videos.all { v ->
            val dirs = v.path.substringBeforeLast('/', "")
            val s = SEASON_DIR.find(dirs)?.groupValues?.get(1)?.toIntOrNull()
                ?: SEASON_DIR.find(releaseName)?.groupValues?.get(1)?.toIntOrNull()
            s == season
        }
        if (!seasonKnown) return null
        return videos.filter { v ->
            val base = v.path.substringAfterLast('/').substringBeforeLast('.')
            BARE_EPISODE.find(base)?.groupValues?.get(1)?.toIntOrNull() == episode
        }.singleOrNull()
    }

    /** A dedicated episode file beats a double-episode file that also contains it. */
    private fun List<FileRef>.preferSingleEpisode(season: Int): FileRef =
        minWith(compareBy<FileRef> { episodesIn(it.path.substringAfterLast('/'), season).size.let { n -> if (n == 0) 99 else n } }
            .thenByDescending { it.sizeBytes })
}
