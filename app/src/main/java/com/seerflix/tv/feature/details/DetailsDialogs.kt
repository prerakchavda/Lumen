package com.seerflix.tv.feature.details

import com.seerflix.tv.ui.theme.focusRing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.seerflix.tv.ui.components.tvClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.ThumbUp as OutlinedThumbUp
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.ArrServerOption
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CastMember
import com.seerflix.tv.core.model.DownloadProgressInfo
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExtrasItem
import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.PlaylistSummary
import com.seerflix.tv.core.model.RelatedVideoItem
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.feature.player.PlayerTrackSelection
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.ui.components.AvailabilityBadge
import com.seerflix.tv.ui.components.TitleMetaLine
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay


@Composable
internal fun AddToPlaylistDialog(
    itemTitle: String,
    playlists: List<PlaylistSummary>,
    onSelectPlaylist: (playlistId: String, playlistName: String) -> Unit,
    onCreatePlaylist: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    var newName by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        // Re-run when the playlists arrive: the first row replaces the field as the focus target.
        LaunchedEffect(playlists.isEmpty()) {
            delay(40L)
            runCatching { firstFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(460.dp)
                .heightIn(max = 520.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, shape)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(strings.actionAddToPlaylist, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(itemTitle, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            playlists.forEachIndexed { idx, pl ->
                var focused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = (if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (focused) colors.white else colors.surface)
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onSelectPlaylist(pl.id, pl.name) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = pl.name,
                        color = if (focused) colors.deepBlack else colors.white,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = strings.playlistItemCount.format(pl.itemCount),
                        color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(strings.playlistCreateNew, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            // TV-safe field: the D-pad passes over it; OK opens the keyboard.
            com.seerflix.tv.ui.components.TvTextFieldContainer(
                modifier = Modifier.fillMaxWidth(),
                focusRingColor = colors.accent,
                containerFocusRequester = if (playlists.isEmpty()) firstFocus else null
            ) { fieldModifier ->
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text(strings.playlistNameHint, color = colors.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.white,
                        unfocusedTextColor = colors.white,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.badgeBorder
                    ),
                    modifier = fieldModifier.fillMaxWidth()
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroPillButton(
                    text = strings.playlistCreateNew,
                    icon = Icons.Filled.Add,
                    isPrimary = true,
                    onClick = { if (newName.isNotBlank()) onCreatePlaylist(newName) }
                )
                HeroPillButton(
                    text = strings.actionCancel,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
internal fun MediaInfoDialog(
    item: UnifiedMediaItem,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val closeFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(40L)
            runCatching { closeFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(620.dp)
                .heightIn(max = 540.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, shape)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.mediaInfoDialogTitle, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(item.title, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            item.mediaFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                MediaInfoRow(strings.mediaInfoFile, path)
            }
            item.mediaContainer?.takeIf { it.isNotBlank() }?.let { container ->
                MediaInfoRow(strings.mediaInfoContainer, container.uppercase())
            }
            item.mediaFileSizeBytes?.takeIf { it > 0L }?.let { bytes ->
                val gb = bytes / (1024.0 * 1024.0 * 1024.0)
                val formatted = if (gb >= 1.0) String.format(java.util.Locale.US, "%.2f GB", gb)
                else String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                MediaInfoRow(strings.mediaInfoSize, formatted)
            }
            item.mediaBitrate?.takeIf { it > 0L }?.let { bps ->
                MediaInfoRow(strings.mediaInfoBitrate, String.format(java.util.Locale.US, "%.1f Mbps", bps / 1_000_000.0))
            }
            if (item.mediaStreamSpecs.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(strings.mediaInfoStreams, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                item.mediaStreamSpecs.forEach { s ->
                    val details = listOfNotNull(
                        s.codec,
                        s.resolution,
                        s.hdrFormat,
                        s.bitDepth?.let { "${it}-bit" },
                        s.channels?.let {
                            when (it) {
                                8 -> "7.1"
                                6 -> "5.1"
                                2 -> "2.0"
                                else -> "${it}ch"
                            }
                        },
                        s.language,
                        s.bitrate?.takeIf { it > 0L }?.let {
                            if (it >= 1_000_000L) String.format(java.util.Locale.US, "%.1f Mbps", it / 1_000_000.0)
                            else "${it / 1000L} kbps"
                        },
                        if (s.isForced) strings.playerForcedBadge else null
                    ).distinct().joinToString(" • ")
                    // Jellyfin's MediaStream.Type; unknown types (EmbeddedImage, Data, ...) stay as sent.
                    val typeLabel = when (s.type.lowercase()) {
                        "video" -> strings.mediaInfoStreamVideo
                        "audio" -> strings.mediaInfoStreamAudio
                        "subtitle" -> strings.mediaInfoStreamSubtitle
                        else -> s.type
                    }
                    MediaInfoRow(typeLabel, details.ifBlank { s.title })
                }
            }
            Spacer(Modifier.height(10.dp))
            HeroPillButton(
                text = strings.commonClose,
                icon = Icons.Filled.Close,
                isPrimary = true,
                onClick = onDismiss,
                modifier = Modifier.focusRequester(closeFocus)
            )
        }
    }
}

@Composable
private fun MediaInfoRow(label: String, value: String) {
    val colors = SeerflixTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(90.dp)
        )
        Text(
            text = value,
            color = colors.white,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun TrackPickerDialog(
    title: String,
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    onPlayWithSelection: (audioIndex: Int?, subtitleIndex: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    // null = "Default": nothing explicit is sent and the profile's preferred audio language /
    // subtitle mode decide in the player. Only a track the user actually picks is sent.
    var selectedAudio by remember { mutableStateOf<Int?>(null) }
    // null = "Default", SUBTITLE_OFF = explicitly off, otherwise the picked stream index.
    var selectedSub by remember { mutableStateOf<Int?>(null) }
    val playFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(40L)
            runCatching { playFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(520.dp)
                .heightIn(max = 540.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, shape)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.trackPickerTitle, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(title, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            if (audioTracks.isNotEmpty()) {
                Text(strings.playerAudioTracks, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                TrackPickerOptionRow(
                    label = strings.commonDefault,
                    selected = selectedAudio == null,
                    onClick = { selectedAudio = null }
                )
                audioTracks.forEach { track ->
                    TrackPickerOptionRow(
                        label = listOfNotNull(
                            track.language?.uppercase(),
                            track.label.takeIf { it.isNotBlank() },
                            track.codec?.uppercase()
                        ).distinct().joinToString(" • "),
                        selected = selectedAudio == track.index,
                        onClick = { selectedAudio = track.index }
                    )
                }
            }

            if (subtitleTracks.isNotEmpty()) {
                Text(strings.settingsSubtitlesSection, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                TrackPickerOptionRow(
                    label = strings.commonDefault,
                    selected = selectedSub == null,
                    onClick = { selectedSub = null }
                )
                TrackPickerOptionRow(
                    label = strings.optionOff,
                    selected = selectedSub == PlayerTrackSelection.SUBTITLE_OFF,
                    onClick = { selectedSub = PlayerTrackSelection.SUBTITLE_OFF }
                )
                subtitleTracks.forEach { track ->
                    TrackPickerOptionRow(
                        label = listOfNotNull(
                            track.language?.uppercase(),
                            track.label.takeIf { it.isNotBlank() },
                            track.codec?.uppercase(),
                            if (track.isForced) strings.playerForcedBadge else null
                        ).distinct().joinToString(" • "),
                        selected = selectedSub == track.index,
                        onClick = { selectedSub = track.index }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroPillButton(
                    text = strings.trackPickerPlayWithSelection,
                    icon = Icons.Filled.PlayArrow,
                    isPrimary = true,
                    onClick = { onPlayWithSelection(selectedAudio, selectedSub) },
                    modifier = Modifier.focusRequester(playFocus)
                )
                HeroPillButton(
                    text = strings.actionCancel,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
private fun TrackPickerOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) colors.white else if (selected) colors.surfaceElevated else colors.surface)
            .border(1.dp, if (selected) colors.accent else Color.Transparent, RoundedCornerShape(6.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = if (focused) colors.deepBlack else colors.white,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = if (focused) colors.deepBlack else colors.accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun DeleteConfirmDialog(
    title: String,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    var stepTwo by remember { mutableStateOf(false) }
    val cancelFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(40L)
            runCatching { cancelFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(480.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.accent, shape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.deleteConfirmTitle.format(title), color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(strings.deleteConfirmBody, color = colors.textSecondary, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroPillButton(
                    text = strings.actionCancel,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(cancelFocus)
                )
                HeroPillButton(
                    text = if (stepTwo) strings.deleteConfirmStep2 else strings.deleteConfirmStep1,
                    icon = Icons.Filled.DeleteOutline,
                    isPrimary = true,
                    onClick = {
                        if (!stepTwo) stepTwo = true else onConfirmDelete()
                    }
                )
            }
        }
    }
}

@Composable
internal fun EpisodeActionDialog(
    episode: EpisodeSummary,
    onPlay: () -> Unit,
    onPlayFromBeginning: () -> Unit,
    onToggleWatched: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    DetailsMoreMenu(
        title = strings.episodeCodeTitle.format(episode.seasonNumber, episode.episodeNumber, episode.name),
        actions = buildList {
            add(MoreAction(Icons.Filled.PlayArrow, if (episode.resumePositionTicks > 0L) strings.actionResume else strings.actionPlay, onPlay))
            if (episode.resumePositionTicks > 0L) {
                add(MoreAction(Icons.Filled.Replay, strings.actionPlayFromBeginning, onPlayFromBeginning))
            }
            add(
                MoreAction(
                    if (episode.isWatched) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    if (episode.isWatched) strings.actionMarkUnwatched else strings.actionMarkWatched,
                    onToggleWatched
                )
            )
        },
        onDismiss = onDismiss
    )
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ThemeSongPlayerEffect(
    themeSongUrl: String?,
    mediaHttpClient: okhttp3.OkHttpClient,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner
) {
    val context = LocalContext.current
    val screensaverVisible = com.seerflix.tv.ui.components.LocalScreensaverVisible.current
    val playerHolder = remember { arrayOfNulls<androidx.media3.exoplayer.ExoPlayer>(1) }
    androidx.compose.runtime.DisposableEffect(themeSongUrl, lifecycleOwner) {
        if (themeSongUrl.isNullOrBlank()) {
            onDispose { }
        } else {
            val dataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(mediaHttpClient)
            val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
            val player = androidx.media3.exoplayer.ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    volume = 0.25f
                    // Played once per visit, like a title card: a looping song on a TV left on a
                    // Details page (or under the screensaver) gets old fast.
                    repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
                    setMediaItem(androidx.media3.common.MediaItem.fromUri(themeSongUrl))
                    playWhenReady = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    prepare()
                }
            playerHolder[0] = player
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> runCatching {
                        if (player.playbackState != androidx.media3.common.Player.STATE_ENDED) player.playWhenReady = true
                    }
                    Lifecycle.Event.ON_PAUSE -> runCatching { player.playWhenReady = false }
                    // Covered by the player or another screen: free the decoder and audio track.
                    Lifecycle.Event.ON_STOP -> runCatching { player.stop() }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                playerHolder[0] = null
                runCatching {
                    player.stop()
                    player.release()
                }
            }
        }
    }
    LaunchedEffect(screensaverVisible) {
        val player = playerHolder[0] ?: return@LaunchedEffect
        if (screensaverVisible) {
            runCatching { player.playWhenReady = false }
        } else if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            player.playbackState == androidx.media3.common.Player.STATE_READY
        ) {
            runCatching { player.playWhenReady = true }
        }
    }
}

