package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private const val SECONDS_PER_DAY = 86_400L

/** Past shows of a catch-up channel, newest first, grouped by day, in a TiviMate right-side drawer. */
@Composable
internal fun CatchupDialog(state: IptvCatchupState, onPlay: (IptvProgramme) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 520.dp) {
        CatchupHeader(state.channel)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        val nowSec = System.currentTimeMillis() / MS_PER_SECOND
        val shows = remember(state.programmes, nowSec) {
            // Panels that flag recorded shows: list only those. Others don't flag any: list the archive window.
            if (state.programmes.any { it.hasArchive }) {
                state.programmes.filter { it.hasArchive || it.isOnAir(nowSec) }
            } else {
                state.programmes
            }
        }
        when {
            state.loading -> CatchupFooter(S.iptvCatchupLoading, muted = true, first = first, onDismiss = onDismiss)
            state.failed -> CatchupFooter(S.iptvCatchupFailed, muted = false, first = first, onDismiss = onDismiss)
            shows.isEmpty() -> CatchupFooter(S.iptvCatchupEmpty, muted = false, first = first, onDismiss = onDismiss)
            else -> CatchupShowList(
                shows = shows,
                nowSec = nowSec,
                first = first,
                onPlay = onPlay,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
    }
}

@Composable
private fun CatchupHeader(channel: IptvChannel) {
    val colors = SeerflixTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel.logoUrl, size = 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(S.iptvCatchup, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                channel.name,
                color = TiviPalette.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CatchupFooter(
    message: String,
    muted: Boolean,
    first: FocusRequester,
    onDismiss: () -> Unit
) {
    Text(
        message,
        color = if (muted) TiviPalette.textMuted else TiviPalette.textSecondary,
        fontSize = 14.sp
    )
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { first.requestFocus() }
    }
    Spacer(Modifier.weight(1f))
    ActionButton(
        S.iptvClose,
        primary = true,
        modifier = Modifier.fillMaxWidth().focusRequester(first),
        onClick = onDismiss
    )
}

@Composable
private fun CatchupShowList(
    shows: List<IptvProgramme>,
    nowSec: Long,
    first: FocusRequester,
    onPlay: (IptvProgramme) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { first.requestFocus() }
    }
    val today = S.iptvToday
    val yesterday = S.iptvYesterday
    val timeFmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    LazyColumn(modifier = modifier.focusGroup()) {
        itemsIndexed(shows, key = { _, p -> p.startEpochSec }) { index, p ->
            val day = dayLabel(p.startEpochSec, today, yesterday)
            val showHeader = index == 0 || dayLabel(shows[index - 1].startEpochSec, today, yesterday) != day
            if (showHeader) {
                Text(
                    day,
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(
                        start = 10.dp,
                        top = if (index == 0) 0.dp else 12.dp,
                        bottom = 4.dp
                    )
                )
            }
            CatchupShowRow(
                programme = p,
                timeText = timeFmt.format(Date(p.startEpochSec * MS_PER_SECOND)),
                onAir = p.isOnAir(nowSec),
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                onClick = { onPlay(p) }
            )
        }
    }
}

@Composable
private fun CatchupShowRow(
    programme: IptvProgramme,
    timeText: String,
    onAir: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    ListRow(selected = onAir, modifier = modifier, onClick = onClick, verticalPadding = 8.dp) { focused ->
        Text(
            timeText,
            color = if (focused) TiviPalette.textPrimary else TiviPalette.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.width(66.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                programme.title,
                color = TiviPalette.textPrimary,
                fontSize = 14.sp,
                fontWeight = if (focused || onAir) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            programme.description?.let {
                Text(
                    it,
                    color = TiviPalette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onAir) {
            Spacer(Modifier.width(8.dp))
            TechBadge(
                text = S.iptvWatchFromStart,
                background = colors.accent.copy(alpha = 0.2f),
                textColor = TiviPalette.textPrimary,
                borderColor = colors.accent.copy(alpha = 0.5f)
            )
        }
    }
}

private fun dayLabel(epochSec: Long, today: String, yesterday: String): String {
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis / MS_PER_SECOND
    return when {
        epochSec >= todayStart -> today
        epochSec >= todayStart - SECONDS_PER_DAY -> yesterday
        else -> DateFormat.getDateInstance(DateFormat.FULL).format(Date(epochSec * MS_PER_SECOND))
    }
}

/** Hold OK on a provider category: move it to the top, or hide it (TiviMate right-side drawer). */
@Composable
internal fun CategoryMenuDialog(
    entry: IptvCategoryEntry,
    pinned: Boolean,
    onTogglePin: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 400.dp) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Text(
            text = AppStrings.current.iptvGroupOptions.uppercase(),
            color = colors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            entry.name,
            color = TiviPalette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        ActionButton(
            if (pinned) S.iptvRemoveFromTop else S.iptvMoveToTop,
            primary = true,
            modifier = Modifier.fillMaxWidth().focusRequester(first)
        ) {
            onTogglePin()
            onDismiss()
        }
        ActionButton(S.iptvHideCategory, primary = false, modifier = Modifier.fillMaxWidth()) {
            onHide()
            onDismiss()
        }
        Spacer(Modifier.weight(1f))
        ActionButton(S.iptvCancel, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Brings hidden categories back (all sections) in a right-side drawer. */
@Composable
internal fun HiddenCategoriesDialog(hidden: Map<String, String>, onUnhide: (String) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 460.dp) {
        LaunchedEffect(hidden.isEmpty()) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Text(S.iptvHiddenTitle, color = TiviPalette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        if (hidden.isEmpty()) {
            Text(S.iptvHiddenEmpty, color = TiviPalette.textSecondary, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            ActionButton(
                S.iptvClose,
                primary = true,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onDismiss
            )
            return@SideDrawerDialog
        }
        Text(S.iptvHiddenHint, color = TiviPalette.textMuted, fontSize = 13.sp)
        HiddenCategoriesList(
            hidden = hidden,
            first = first,
            onUnhide = onUnhide,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        ActionButton(S.iptvClose, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

@Composable
private fun HiddenCategoriesList(
    hidden: Map<String, String>,
    first: FocusRequester,
    onUnhide: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val sectionNames = mapOf(
        IptvSection.LIVE.name to S.iptvSectionLive,
        IptvSection.MOVIES.name to S.iptvSectionMovies,
        IptvSection.SERIES.name to S.iptvSectionSeries
    )
    val entries = hidden.entries.sortedWith(compareBy({ it.key.substringBefore(':') }, { it.value.lowercase() }))
    LazyColumn(modifier = modifier.focusGroup()) {
        itemsIndexed(entries, key = { _, e -> e.key }) { index, e ->
            ListRow(
                selected = false,
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                onClick = { onUnhide(e.key) }
            ) { focused ->
                Text(
                    e.value.ifBlank { e.key.substringAfter(':') },
                    color = TiviPalette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    sectionNames[e.key.substringBefore(':')].orEmpty(),
                    color = if (focused) colors.accent else TiviPalette.textMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

/** A show picked in the guide that isn't on now, shown in a TiviMate right-side drawer. */
@Composable
internal fun ProgrammeDialog(
    channel: IptvChannel,
    programme: IptvProgramme,
    onWatchChannel: () -> Unit,
    onWatchCatchup: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 460.dp) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel.logoUrl, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    channel.name,
                    color = TiviPalette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    dayLabel(programme.startEpochSec, S.iptvToday, S.iptvYesterday) + " · " + timeRange(programme),
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Text(programme.title, color = TiviPalette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        programme.description?.let {
            Text(
                it,
                color = TiviPalette.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.weight(1f))
        if (onWatchCatchup != null) {
            ActionButton(
                S.iptvWatchFromStart,
                primary = true,
                icon = Icons.Filled.History,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onWatchCatchup
            )
            ActionButton(
                S.iptvWatchNow,
                primary = false,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
                onClick = onWatchChannel
            )
        } else {
            ActionButton(
                S.iptvWatchNow,
                primary = true,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onWatchChannel
            )
        }
        ActionButton(S.iptvClose, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}
