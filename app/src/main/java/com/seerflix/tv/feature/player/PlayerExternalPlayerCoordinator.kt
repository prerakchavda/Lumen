package com.seerflix.tv.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.player.ExternalPlayerHelper
import kotlinx.coroutines.flow.StateFlow

/** Hands playback to another app (an external video player, or YouTube for a trailer). */
internal class PlayerExternalPlayerCoordinator(
    private val uiState: StateFlow<PlayerUiState>,
    private val reporting: PlayerReportingCoordinator,
    private val strings: () -> UiStrings,
    private val showFeedback: (String) -> Unit
) {
    /**
     * Hands the current item to an external player. With [launchForResult] (an activity-result
     * launcher) the player is started for a result, so the position it returns ([resultPositionMs])
     * becomes the Jellyfin resume point instead of the hand-off point.
     */
    fun open(context: Context, currentPosMs: Long, launchForResult: ((Intent) -> Unit)?) {
        val session = uiState.value.session ?: return
        reporting.reportStopped(currentPosMs)
        val streamUrl = session.directPlayUrl ?: session.streamUrl
        val launched = if (launchForResult != null) {
            val intent = ExternalPlayerHelper.buildLaunchIntent(
                context = context,
                streamUrl = streamUrl,
                title = session.title,
                positionMs = currentPosMs,
                externalSubtitles = session.externalSubtitleFiles,
                chooserTitle = strings().playerOpenWithExternal,
                forResult = true
            )
            runCatching {
                com.seerflix.tv.core.data.AppRelock.expectReturn()
                launchForResult(intent)
            }.isSuccess
        } else {
            ExternalPlayerHelper.launchExternalPlayer(
                context = context,
                streamUrl = streamUrl,
                title = session.title,
                positionMs = currentPosMs,
                externalSubtitles = session.externalSubtitleFiles,
                chooserTitle = strings().playerOpenWithExternal
            )
        }
        if (launched) {
            reporting.markExternalHandoff(session.playSessionId)
        } else {
            // Playback goes on here: report this session as playing again (the hand-off already
            // reported it stopped, after which the server-side reporting drops its progress).
            reporting.restartAfterFailedHandoff(session.playSessionId, currentPosMs)
            showFeedback(strings().detailsNoExternalPlayer)
        }
    }

    /**
     * The external player closed. MX Player / Just Player return "position", VLC "extra_position":
     * that position is reported as the session's stop (the hand-off already reported one at the
     * hand-off point, which would otherwise stay the resume point) and returned so playback here
     * continues from it. Null when the player returned none (e.g. Kodi): nothing changes then.
     */
    fun resultPositionMs(data: Intent?): Long? {
        val session = uiState.value.session
            ?.takeIf { !it.isLiveTv && reporting.isExternalHandoff(it.playSessionId) }
        val positionMs = session?.let {
            ExternalPlayerHelper.resultPositionMs(data, runtimeMs = it.runtimeTicks / TICKS_PER_MS)
        }
        val reported = session?.takeIf { !it.isTrailer && !it.isCinemaIntro }
        if (reported != null && positionMs != null) reporting.reportExternalPosition(reported, positionMs)
        return positionMs
    }

    /** Opens the trailer on YouTube itself; false when no app can show it. */
    fun openTrailer(context: Context, youtubeKey: String?): Boolean {
        val key = youtubeKey?.takeIf { it.isNotBlank() } ?: return false
        val uri = Uri.parse("https://www.youtube.com/watch?v=${Uri.encode(key)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            com.seerflix.tv.core.data.AppRelock.expectReturn()
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
