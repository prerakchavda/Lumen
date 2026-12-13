package com.seerflix.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.GameState
import com.seerflix.tv.core.data.LiveGame

/** "● BOS 85 – LAL 88 · Q3 - 5:12": the score of a game on Live TV (red dot while it is on). */
@Composable
fun LiveScoreChip(
    game: LiveGame,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    showDetail: Boolean = true
) {
    val live = game.state == GameState.IN
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 1.dp)
    ) {
        if (live) {
            Box(Modifier.size(7.dp).background(Color(0xFFE53935), CircleShape))
        }
        Text(
            text = game.scoreLine,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        if (showDetail && game.detail.isNotBlank()) {
            Text(
                text = game.detail,
                color = if (live) Color(0xFFFFCDD2) else Color(0xFFBDBDBD),
                fontSize = fontSize * 0.9f,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
