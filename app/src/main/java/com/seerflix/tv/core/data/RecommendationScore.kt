package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinItemDto

private const val NEUTRAL_RATING = 6.0
private const val LIBRARY_AFFINITY_WEIGHT = 2.0
private const val UNWATCHED_RATING_WEIGHT = 0.5
private const val SHORT_RATING_WEIGHT = 0.4
private const val FORGOTTEN_RATING_WEIGHT = 0.3

private fun ratingDelta(rating: Double?): Double = (rating ?: NEUTRAL_RATING) - NEUTRAL_RATING

internal enum class LibraryScore(private val ratingWeight: Double) {
    UNWATCHED(UNWATCHED_RATING_WEIGHT),
    SHORT_FEATURE(SHORT_RATING_WEIGHT),
    FORGOTTEN(FORGOTTEN_RATING_WEIGHT);

    fun rank(item: JellyfinItemDto, affinity: Double): Double =
        affinity * LIBRARY_AFFINITY_WEIGHT + ratingDelta(item.communityRating) * ratingWeight
}

internal object RecommendationScore {
    private const val RANK_DECAY = 0.12
    private const val REPEAT_HIT_BONUS = 0.6
    private const val AFFINITY_WEIGHT = 1.2
    private const val RATING_WEIGHT = 0.15
    private const val PLAYABLE_BONUS = 0.5

    fun contribution(weight: Double, rank: Int): Double = weight / (1.0 + rank * RANK_DECAY)

    fun combine(item: UnifiedMediaItem, score: Double, hits: Int, affinity: Double): Double =
        score + (hits - 1) * REPEAT_HIT_BONUS +
            affinity * AFFINITY_WEIGHT +
            ratingDelta(item.voteAverage) * RATING_WEIGHT +
            (if (item.isPlayable) PLAYABLE_BONUS else 0.0)
}
