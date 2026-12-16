package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class HomeLiveActions(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<HomeUiState>,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val language: () -> UiStrings,
    private val showActionFeedback: (String) -> Unit
) {
    private val strings: UiStrings get() = language()

    fun openLiveTvMenu(channel: LiveTvChannel, program: LiveTvProgram? = null) {
        uiState.update { it.copy(liveTvMenuChannel = channel, liveTvMenuProgram = program) }
    }

    fun dismissLiveTvMenu() {
        uiState.update { it.copy(liveTvMenuChannel = null, liveTvMenuProgram = null) }
    }

    /** Hides [channel] from the guide, On Now and surfing for this profile (or shows it again). */
    fun toggleLiveTvChannelHidden(channel: LiveTvChannel) {
        val profile = uiState.value.profile ?: return
        val hide = channel.id !in profile.hiddenLiveChannelIds
        val transform: (UserProfile) -> UserProfile = { p ->
            p.copy(
                hiddenLiveChannelIds = if (hide) {
                    (p.hiddenLiveChannelIds - channel.id) + channel.id
                } else {
                    p.hiddenLiveChannelIds - channel.id
                }
            )
        }
        uiState.update {
            it.copy(
                profile = it.profile?.let(transform),
                liveTvMenuChannel = null,
                liveTvMenuProgram = null
            )
        }
        scope.launch(Dispatchers.IO) {
            com.seerflix.tv.core.player.runCatchingCancellable { authRepository.updateProfile(profile.id, transform) }
        }
    }

    /** Sets (or clears) a reminder for an upcoming [program] on [channel]. */
    fun toggleLiveTvReminder(channel: LiveTvChannel, program: LiveTvProgram) {
        val profile = uiState.value.profile ?: return
        val now = System.currentTimeMillis()
        val exists = profile.liveTvReminders.any { it.programId == program.id }
        if (!exists && program.startMs <= now) return
        val reminder = com.seerflix.tv.core.model.LiveTvReminder(
            programId = program.id,
            channelId = channel.id,
            title = program.title,
            channelName = channel.name,
            channelNumber = channel.number,
            startMs = program.startMs,
            endMs = program.endMs
        )
        val transform: (UserProfile) -> UserProfile = { p ->
            p.copy(
                liveTvReminders = if (exists) {
                    p.liveTvReminders.filterNot { it.programId == program.id }
                } else {
                    UserProfile.withReminder(p.liveTvReminders, reminder, now)
                }
            )
        }
        uiState.update { it.copy(profile = it.profile?.let(transform)) }
        if (!exists) {
            val locale = java.util.Locale.forLanguageTag(strings.languageCode)
            val zone = java.time.ZoneId.systemDefault()
            val at = java.time.Instant.ofEpochMilli(program.startMs)
            val day = java.time.format.DateTimeFormatter.ofPattern("EEE", locale).withZone(zone).format(at)
            val time = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
                .withLocale(locale).withZone(zone).format(at)
            showActionFeedback(strings.liveReminderSet.format("$day $time"))
        }
        scope.launch(Dispatchers.IO) {
            com.seerflix.tv.core.player.runCatchingCancellable { authRepository.updateProfile(profile.id, transform) }
        }
    }

    fun toggleLiveTvChannelFavorite(channel: LiveTvChannel) {
        val userId = uiState.value.profile?.jellyfinUserId?.takeIf { it.isNotBlank() } ?: return
        val newFav = !channel.isFavorite
        fun applyFavorite(favorite: Boolean) = uiState.update { state ->
            if (state.profile?.jellyfinUserId != userId) return@update state
            // Not re-sorted here: the focused row would jump elsewhere in the guide. The server's
            // favourites-first order applies on the next load.
            val updatedChannels = state.liveTvChannels.map {
                if (it.id == channel.id) it.copy(isFavorite = favorite) else it
            }
            val updatedMenu = state.liveTvMenuChannel?.let {
                if (it.id == channel.id) it.copy(isFavorite = favorite) else it
            }
            state.copy(liveTvChannels = updatedChannels, liveTvMenuChannel = updatedMenu)
        }
        applyFavorite(newFav)
        scope.launch(Dispatchers.IO) {
            catalogRepository.toggleLiveTvChannelFavorite(userId, channel.id, newFav)
                .onFailure { applyFavorite(!newFav) }
        }
    }
}
