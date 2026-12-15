package com.seerflix.tv.feature.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import com.seerflix.tv.core.player.SkipSegmentType

/** Shared screen-local snapshot state. Position reads stay deferred to the seek-bar composables. */
@Stable
internal class PlayerOverlayState {
    val isPlaying = mutableStateOf(true)
    val currentPosMs = mutableLongStateOf(0L)
    val durationMs = mutableLongStateOf(0L)
    val osdVisible = mutableStateOf(true)
    val activeSheet = mutableStateOf<PlayerSheet?>(null)
    val showEpisodesDrawer = mutableStateOf(false)
    val showPausedScreensaver = mutableStateOf(false)
    val showPauseInfo = mutableStateOf(false)
    val focusedOsdActionLabel = mutableStateOf<String?>(null)
    val tracksRevision = mutableIntStateOf(0)
    val scrubPreviewMs = mutableStateOf<Long?>(null)
    val liveStreamStats = mutableStateOf<LiveStreamStats?>(null)
    val autoSkipUndoPrompt = mutableStateOf<Pair<SkipSegmentType, Long>?>(null)
    val subtitleOffsetHudText = mutableStateOf<String?>(null)
    val audioOffsetHudText = mutableStateOf<String?>(null)
    val sleepTimerHudText = mutableStateOf<String?>(null)
    val syncPlayNotice = mutableStateOf<String?>(null)
    val channelNumberBuffer = mutableStateOf("")
    val liveBehindMs = mutableStateOf<Long?>(null)
    val playbackEnded = mutableStateOf(false)
    val postPlayDismissedFor = mutableStateOf<String?>(null)
}
