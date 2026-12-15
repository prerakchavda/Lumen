package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.UnifiedMediaItem
import java.time.LocalDate
import kotlin.math.abs

/** Keep the two providers' rank curves separate while scoring user preferences identically. */
internal class SeasonalRanking(
    private val affinity: Map<String, Double>,
    private val taste: TasteData,
    excludeGenreNames: Set<String>,
    today: LocalDate,
    profileId: String,
    rowId: String
) {
    private val excluded = excludeGenreNames.mapTo(HashSet()) { DiscoveryEngine.normalizeGenre(it) }
    private val seed = today.toEpochDay() * DAY_WEIGHT + profileId.hashCode() * PROFILE_WEIGHT +
        rowId.hashCode() * ROW_WEIGHT

    fun merge(
        owned: List<UnifiedMediaItem>,
        discovered: List<UnifiedMediaItem>,
        limit: Int
    ): List<UnifiedMediaItem> {
        val merged = LinkedHashMap<String, Ranked>()
        rankDiscovery(discovered, merged)
        blendLibrary(owned, merged)
        return merged.values.sortedByDescending { it.score }.take(limit).map { it.item }
    }

    private fun rankDiscovery(items: List<UnifiedMediaItem>, merged: MutableMap<String, Ranked>) {
        items.forEachIndexed { index, item ->
            if (allowed(item)) {
                val key = DiscoveryEngine.identity(item)
                val rank = DISCOVERY_WEIGHT / (1.0 + index * DISCOVERY_DECAY)
                val bonus = if (item.isPlayable) PLAYABLE_BONUS else 0.0
                val score = score(item, key, rank + bonus)
                val existing = merged[key]
                if (existing == null || score > existing.score) {
                    merged[key] = Ranked(preferPlayable(item, existing), score)
                }
            }
        }
    }

    private fun blendLibrary(items: List<UnifiedMediaItem>, merged: MutableMap<String, Ranked>) {
        items.forEachIndexed { index, item ->
            if (allowed(item)) {
                val key = DiscoveryEngine.identity(item)
                val rank = LIBRARY_WEIGHT / (1.0 + index * LIBRARY_DECAY)
                val score = score(item, key, rank + LIBRARY_BONUS)
                val existing = merged[key]
                val combined = if (existing == null) score else maxOf(existing.score, score) + MATCH_BONUS
                val chosen = if (item.isPlayable || existing == null) item else existing.item
                merged[key] = Ranked(chosen, combined)
            }
        }
    }

    private fun preferPlayable(item: UnifiedMediaItem, previous: Ranked?): UnifiedMediaItem =
        if (previous != null && previous.item.isPlayable && !item.isPlayable) previous.item else item

    private fun allowed(item: UnifiedMediaItem): Boolean {
        if (taste.isNotInterested(item) || taste.ratingFor(item) == TasteRating.DISLIKE) return false
        return excluded.isEmpty() || item.genres.none { DiscoveryEngine.normalizeGenre(it) in excluded }
    }

    private fun score(item: UnifiedMediaItem, key: String, base: Double): Double {
        val affinityBonus = DiscoveryEngine.affinityOf(item.genres, affinity) * AFFINITY_WEIGHT
        val rating = item.voteAverage ?: DEFAULT_RATING
        val ratingBonus = ((rating - NEUTRAL_RATING) * RATING_WEIGHT).coerceIn(MIN_RATING_BONUS, MAX_RATING_BONUS)
        return base + affinityBonus + ratingBonus + dailyJitter(key)
    }

    private fun dailyJitter(key: String): Double {
        // MurmurHash3 fmix64. Retain the existing sequence across app upgrades.
        var value = seed + key.hashCode()
        value = (value xor (value ushr MIX_SHIFT)) * FIRST_MULTIPLIER
        value = (value xor (value ushr MIX_SHIFT)) * SECOND_MULTIPLIER
        value = value xor (value ushr MIX_SHIFT)
        return abs(value % BUCKETS).toDouble() / BUCKETS * JITTER_WEIGHT
    }

    private data class Ranked(val item: UnifiedMediaItem, val score: Double)

    private companion object {
        const val DISCOVERY_WEIGHT = 3.0
        const val DISCOVERY_DECAY = 0.14
        const val PLAYABLE_BONUS = 1.1
        const val LIBRARY_WEIGHT = 2.6
        const val LIBRARY_DECAY = 0.16
        const val LIBRARY_BONUS = 1.4
        const val MATCH_BONUS = 0.6
        const val AFFINITY_WEIGHT = 0.8
        const val DEFAULT_RATING = 6.5
        const val NEUTRAL_RATING = 6.0
        const val RATING_WEIGHT = 0.18
        const val MIN_RATING_BONUS = -0.4
        const val MAX_RATING_BONUS = 0.7
        const val DAY_WEIGHT = 31L
        const val PROFILE_WEIGHT = 17L
        const val ROW_WEIGHT = 13L
        const val MIX_SHIFT = 33
        const val FIRST_MULTIPLIER = -49064778989728563L
        const val SECOND_MULTIPLIER = -4265267296055464877L
        const val BUCKETS = 10_000L
        const val JITTER_WEIGHT = 0.9
    }
}
