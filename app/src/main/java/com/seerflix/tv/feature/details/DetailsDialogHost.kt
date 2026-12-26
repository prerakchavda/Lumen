package com.seerflix.tv.feature.details

import androidx.compose.runtime.Composable
import com.seerflix.tv.core.model.MediaType

@Composable
internal fun DetailsDialogHost(
    state: DetailsUiState,
    callbacks: DetailsDialogCallbacks
) {
    val item = state.item ?: return
    val extraActions = callbacks.extraActions

    if (state.showRequestModal) {
        RequestQualityModal(
            item = item,
            has4kServer = state.has4kServer,
            arrServers = state.arrServers,
            arrServersLoading = state.arrServersLoading,
            isSubmitting = state.isSubmittingRequest,
            onDismiss = callbacks.onCloseRequestModal,
            onSubmit = callbacks.onSubmitRequest
        )
    }

    if (state.showReportIssueModal) {
        ReportIssueModal(
            title = item.title,
            isSubmitting = state.isReportingIssue,
            onDismiss = callbacks.onCloseReportIssue,
            onSubmit = callbacks.onSubmitIssue
        )
    }

    if (state.showRateMenu) {
        DetailsRateMenu(
            title = item.seriesName ?: item.title,
            current = state.tasteRating,
            onRate = extraActions.onRate,
            onNotInterested = extraActions.onNotInterested,
            onDismiss = extraActions.onDismissRateMenu
        )
    }

    if (state.showPlaylistDialog) {
        AddToPlaylistDialog(
            itemTitle = item.title,
            playlists = state.playlists,
            onSelectPlaylist = extraActions.onAddToPlaylist,
            onCreatePlaylist = extraActions.onCreatePlaylist,
            onDismiss = extraActions.onDismissPlaylistDialog
        )
    }

    if (state.showMediaInfoDialog) {
        MediaInfoDialog(
            item = item,
            onDismiss = extraActions.onDismissMediaInfo
        )
    }

    if (state.showTrackPickerDialog) {
        TrackPickerDialog(
            title = item.title,
            audioTracks = item.availableAudioTracks,
            subtitleTracks = item.availableSubtitleTracks,
            onPlayWithSelection = { audioIdx, subIdx ->
                extraActions.onDismissTrackPicker()
                val sourceId = if (item.mediaType == MediaType.SERIES) null else state.selectedMediaSourceId
                val versionItemId = sourceId?.let { id ->
                    item.mediaVersions.firstOrNull { it.id == id }?.itemId
                }
                // The listed streams are the first version's: their indexes only apply to it.
                val tracksMatchVersion = sourceId == null || sourceId == item.mediaVersions.firstOrNull()?.id
                (versionItemId ?: item.jellyfinId)?.let { id ->
                    extraActions.onPlayWithOptions(
                        id,
                        sourceId,
                        false,
                        audioIdx.takeIf { tracksMatchVersion },
                        subIdx.takeIf { tracksMatchVersion }
                    )
                }
            },
            onDismiss = extraActions.onDismissTrackPicker
        )
    }

    if (state.showDeleteConfirmDialog && item.canDelete) {
        DeleteConfirmDialog(
            title = item.title,
            onConfirmDelete = extraActions.onConfirmDelete,
            onDismiss = extraActions.onDismissDeleteConfirm
        )
    }

    state.episodeMenuTarget?.let { ep ->
        EpisodeActionDialog(
            episode = ep,
            onPlay = {
                extraActions.onDismissEpisodeMenu()
                callbacks.onPlayItem(ep.id, null)
            },
            onPlayFromBeginning = {
                extraActions.onDismissEpisodeMenu()
                extraActions.onPlayWithOptions(ep.id, null, true, null, null)
            },
            onToggleWatched = { extraActions.onToggleEpisodeWatched(ep) },
            onDismiss = extraActions.onDismissEpisodeMenu
        )
    }
}
