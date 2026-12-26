package com.seerflix.tv.feature.search

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.SOURCE_HIT_LIMIT
import com.seerflix.tv.core.iptv.SourceHit
import com.seerflix.tv.core.iptv.lookup
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCES_PAUSE_MS = 400L
private const val GUIDE_LIFETIME_MS = 120_000L

internal fun sameSearchProfile(before: UserProfile?, after: UserProfile?): Boolean =
    before?.id == after?.id && before?.jellyfinUserId == after?.jellyfinUserId &&
        before?.isRestricted == after?.isRestricted && before?.effectiveRatingLimit == after?.effectiveRatingLimit

internal fun guideHits(channels: List<LiveTvChannel>, query: String, time: Long): List<SourceHit> =
    channels.asSequence().mapNotNull { channel ->
        val current = channel.programs.firstOrNull { it.startMs <= time && time < it.endMs }
            ?: channel.currentProgram?.takeIf { it.startMs <= time && (it.endMs == 0L || it.endMs > time) }
        if (channel.name.contains(query, true) || current?.title?.contains(query, true) == true) {
            SourceHit(listOfNotNull(channel.name, current?.title).joinToString(" · "), channelId = channel.id)
        } else {
            null
        }
    }.take(SOURCE_HIT_LIMIT).toList()

internal data class SourcePolicy(val revision: Int, val hideAdult: Boolean, val hidden: Map<String, String>) {
    fun accepts(current: SourcePolicy, activeQuery: String, originalQuery: String): Boolean =
        this == current && activeQuery == originalQuery
}

/** Retain the guide across keystrokes, but never reuse results across account or visibility changes. */
internal class SourceSearch(
    private val scope: CoroutineScope,
    private val auth: AuthRepository,
    private val loadGuide: suspend (String) -> List<LiveTvChannel>,
    private val iptv: IptvRepository,
    private val state: MutableStateFlow<SearchUiState>
) {
    private val guideLock = Any()
    private var sourceJob: Job? = null
    private var guide: Deferred<List<LiveTvChannel>>? = null
    private var guideUser: String? = null
    private var guideTime = 0L
    private var input: String? = null

    private fun policy() = SourcePolicy(iptv.catalogRevision.value, iptv.hideAdult.value, iptv.hiddenCategories.value)

    init {
        scope.launch {
            var previous = policy()
            combine(iptv.catalogRevision, iptv.hideAdult, iptv.hiddenCategories, ::SourcePolicy).collect { fresh ->
                if (previous != fresh) {
                    previous = fresh
                    val query = input
                    clear()
                    if (query != null) search(query)
                }
            }
        }
    }

    fun clear(resetGuide: Boolean = false) {
        input = null
        sourceJob?.cancel()
        sourceJob = null
        state.update { it.copy(sources = emptyMap()) }
        if (resetGuide) {
            synchronized(guideLock) {
                guide?.cancel()
                guide = null
                guideUser = null
                guideTime = 0L
            }
        }
    }

    private fun clearFailedGuide(failed: Deferred<List<LiveTvChannel>>) {
        synchronized(guideLock) {
            if (guide === failed) {
                guide = null
                guideUser = null
                guideTime = 0L
            }
        }
    }

    private fun guideFor(user: String): Deferred<List<LiveTvChannel>> = synchronized(guideLock) {
        val now = System.currentTimeMillis()
        val cached = guide
        val isFresh = cached != null && !cached.isCancelled && guideUser == user
        if (isFresh && now - guideTime in 0L until GUIDE_LIFETIME_MS) {
            return@synchronized cached
        }
        cached?.cancel()
        guideUser = user
        guideTime = now
        val fresh = scope.async(Dispatchers.IO) { loadGuide(user) }
        guide = fresh
        fresh.invokeOnCompletion { cause ->
            if (cause != null) clearFailedGuide(fresh)
        }
        fresh
    }

    fun search(value: String) {
        input = value
        sourceJob?.cancel()
        sourceJob = scope.launch {
            delay(SOURCES_PAUSE_MS)
            val profile = auth.activeProfileFlow.first() ?: return@launch
            if (profile.isRestricted) return@launch
            val expected = policy()
            val currentGuide = guideFor(profile.jellyfinUserId)
            val query = value.trim()
            launch {
                publish("Jellyfin", value, profile, expected) {
                    guideHits(currentGuide.await(), query, System.currentTimeMillis())
                }
            }
            for (section in IptvSection.entries) launch {
                publish(section.name, value, profile, expected) { iptv.lookup(section, query) }
            }
        }
    }

    private suspend fun publish(
        key: String,
        query: String,
        profile: UserProfile,
        expected: SourcePolicy,
        loader: suspend () -> List<SourceHit>
    ) {
        val hits = try {
            withContext(Dispatchers.IO) { loader() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (hits.isEmpty() || !sameSearchProfile(profile, auth.activeProfileFlow.first())) return
        currentCoroutineContext().ensureActive()
        state.update {
            if (expected.accepts(policy(), it.query, query)) it.copy(sources = it.sources + (key to hits)) else it
        }
    }
}
