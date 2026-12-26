package com.seerflix.tv.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.model.SeerrIssueSummary
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

private const val ISSUE_POSTER_ASPECT_RATIO = 2f / 3f
private const val ISSUE_CARD_BORDER_ALPHA = 0.4f
private const val ISSUE_BADGE_ALPHA = 0.2f

@Composable
internal fun IssueItemCard(
    issue: SeerrIssueSummary,
    isAdmin: Boolean,
    isBusy: Boolean,
    callbacks: IssueCardCallbacks
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(corner)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else {
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = ISSUE_CARD_BORDER_ALPHA), corner)
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = callbacks.onClick)
            .padding(14.dp)
    ) {
        IssueCardPoster(issue = issue)
        Spacer(Modifier.width(16.dp))
        IssueCardDetails(issue = issue, modifier = Modifier.weight(1f))
        if (isAdmin) {
            Spacer(Modifier.width(12.dp))
            IssueAdminActionButton(isResolved = issue.isResolved, isBusy = isBusy, callbacks = callbacks)
        }
    }
}

@Composable
private fun IssueAdminActionButton(
    isResolved: Boolean,
    isBusy: Boolean,
    callbacks: IssueCardCallbacks
) {
    val label = when {
        isBusy -> "..."
        isResolved -> "Reopen"
        else -> "Resolve"
    }
    HeroPillButton(
        text = label,
        icon = if (isResolved) Icons.Filled.Refresh else Icons.Filled.Check,
        isPrimary = !isResolved,
        onClick = {
            if (!isBusy) {
                if (isResolved) callbacks.onReopen() else callbacks.onResolve()
            }
        }
    )
}

@Composable
private fun IssueCardPoster(issue: SeerrIssueSummary) {
    val colors = SeerflixTokens.colors
    val posterUrl = issue.posterUrl ?: issue.backdropUrl
    Box(
        modifier = Modifier
            .width(56.dp)
            .aspectRatio(ISSUE_POSTER_ASPECT_RATIO)
            .clip(RoundedCornerShape(4.dp))
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        if (posterUrl.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Filled.Flag,
                contentDescription = issue.title,
                tint = colors.textMuted,
                modifier = Modifier.size(22.dp)
            )
        } else {
            SizedAsyncImage(
                url = posterUrl,
                contentDescription = issue.title,
                width = 56.dp,
                height = 84.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun IssueCardDetails(
    issue: SeerrIssueSummary,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val badgeColor = if (issue.isResolved) colors.matchGreen else colors.pendingAmber
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = issue.title,
                color = colors.white,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor.copy(alpha = ISSUE_BADGE_ALPHA))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (issue.isResolved) "Resolved" else issue.issueType.label,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = issue.message,
            color = colors.textPrimary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = issue.reportedBy,
            color = colors.textSecondary,
            fontSize = 12.sp
        )
    }
}
