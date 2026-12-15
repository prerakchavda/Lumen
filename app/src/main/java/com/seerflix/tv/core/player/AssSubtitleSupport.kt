package com.seerflix.tv.core.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_HOUR
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleTextColor

@Immutable
data class AssStyleSpec(
    val name: String,
    val alignment: Int = 2,
    val primaryColor: Color = Color.White,
    val bold: Boolean = false,
    val italic: Boolean = false
)

@Immutable
data class AssTextSpan(
    val text: String,
    val color: Color = Color.White,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val usesDefaultColor: Boolean = true
)

@Immutable
data class AssCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val alignment: Int = 2,
    val primaryColor: Color = Color.White,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val spans: List<AssTextSpan> = emptyList()
)

object AssSubtitleParser {
    private val alignmentRegex = Regex("""\\an([1-9])""")
    private val colorRegex = Regex("""\\(?:1?c)&H([0-9A-Fa-f]{2,8})&?""")
    private val boldRegex = Regex("""\\b([01])""")
    private val italicRegex = Regex("""\\i([01])""")
    private val drawingRegex = Regex("""\\p([0-9]+)""")
    private val resetRegex = Regex("""\\r([^\\}]*)""")
    private val tagBlockRegex = Regex("""\{([^}]*)\}""")

    private const val DEFAULT_FIELD_COUNT = 10
    private const val DEFAULT_STYLE_INDEX = 3
    private const val MAX_ALIGNMENT = 9

    fun parse(rawContent: String): List<AssCue> {
        val styles = mutableMapOf<String, AssStyleSpec>()
        val cues = mutableListOf<AssCue>()
        var section = ""
        var styleFormat = emptyList<String>()
        var eventFormat = emptyList<String>()
        for (rawLine in rawContent.lineSequence()) {
            val line = rawLine.trim()
            when {
                line.isEmpty() || line.startsWith(";") -> continue
                line.startsWith("[") && line.endsWith("]") -> section = line.lowercase()
                section == "[v4+ styles]" || section == "[v4 styles]" -> when {
                    line.startsWith("Format:", ignoreCase = true) -> styleFormat = readFormat(line)
                    line.startsWith("Style:", ignoreCase = true) ->
                        readStyle(line, styleFormat)?.let { styles[it.name] = it }
                }
                section == "[events]" -> when {
                    line.startsWith("Format:", ignoreCase = true) -> eventFormat = readFormat(line)
                    line.startsWith("Dialogue:", ignoreCase = true) ->
                        readDialogue(line, eventFormat, styles)?.let(cues::add)
                }
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun readFormat(line: String) = line.substringAfter(":").split(",").map { it.trim().lowercase() }

    private fun readStyle(line: String, format: List<String>): AssStyleSpec? {
        val values = line.substringAfter(":").split(",").map { it.trim() }
        fun field(key: String) = values.getOrNull(format.indexOf(key))
        fun enabled(key: String) = when (field(key)) {
            "-1", "1" -> true
            else -> false
        }
        val name = values.getOrNull(format.indexOf("name").coerceAtLeast(0))?.takeIf { it.isNotBlank() }
        return name?.let {
            AssStyleSpec(
                name = it,
                alignment = field("alignment")?.toIntOrNull() ?: 2,
                primaryColor = field("primarycolour")?.let(::parseAssColor) ?: Color.White,
                bold = enabled("bold"),
                italic = enabled("italic")
            )
        }
    }

    private fun readDialogue(
        line: String,
        format: List<String>,
        styles: Map<String, AssStyleSpec>
    ): AssCue? {
        // Limit splitting to preserve commas in the final text field.
        val count = format.size.takeIf { it > 0 } ?: DEFAULT_FIELD_COUNT
        val values = line.substringAfter(":").trimStart().split(",", limit = count)
        fun field(key: String, fallback: Int): String {
            val index = format.indexOf(key).takeIf { it >= 0 } ?: fallback
            return values.getOrNull(index).orEmpty()
        }

        val start = parseTimestampMs(field("start", 1))
        val end = parseTimestampMs(field("end", 2))
        if (start == null || end == null || end <= start) return null
        val name = field("style", DEFAULT_STYLE_INDEX).trim()
        val style = styles[name] ?: AssStyleSpec(name = name)
        return Dialogue(style, styles).cue(field("text", count - 1), start, end)
    }

    private class Dialogue(
        private val base: AssStyleSpec,
        private val styles: Map<String, AssStyleSpec>
    ) {
        private var alignment = base.alignment
        private var color = base.primaryColor
        private var defaultColor = color == Color.White
        private var bold = base.bold
        private var italic = base.italic
        private var drawing = false
        private val spans = mutableListOf<AssTextSpan>()

        fun cue(text: String, start: Long, end: Long): AssCue? {
            var cursor = 0
            tagBlockRegex.findAll(text).forEach { match ->
                append(text, cursor, match.range.first)
                applyTags(match.groupValues[1])
                cursor = match.range.last + 1
            }
            append(text, cursor, text.length)
            val trimmed = trimSpans(spans)
            val cleanText = trimmed.joinToString("") { it.text }.trim()
            if (cleanText.isEmpty()) return null
            val first = trimmed.first()
            return AssCue(
                startMs = start,
                endMs = end,
                text = cleanText,
                alignment = alignment.coerceIn(1, MAX_ALIGNMENT),
                primaryColor = first.color,
                isBold = first.isBold,
                isItalic = first.isItalic,
                spans = trimmed
            )
        }

        private fun append(text: String, start: Int, end: Int) {
            if (drawing || start >= end) return
            val segment = unescapeAssText(text.substring(start, end))
            if (segment.isNotEmpty()) {
                spans += AssTextSpan(
                    text = segment,
                    color = color,
                    isBold = bold,
                    isItalic = italic,
                    usesDefaultColor = defaultColor
                )
            }
        }

        private fun applyTags(block: String) {
            fun Regex.argument() = find(block)?.groupValues?.getOrNull(1)
            resetRegex.argument()?.let {
                val target = styles[it.trim()] ?: base
                color = target.primaryColor
                defaultColor = color == Color.White
                bold = target.bold
                italic = target.italic
            }
            alignmentRegex.argument()?.toIntOrNull()?.let { alignment = it }
            colorRegex.argument()?.let { parseAssColor("&H$it&") }?.let {
                color = it
                defaultColor = false
            }
            boldRegex.argument()?.let { bold = it == "1" }
            italicRegex.argument()?.let { italic = it == "1" }
            drawingRegex.argument()?.toIntOrNull()?.let { drawing = it > 0 }
        }
    }

    private fun unescapeAssText(segment: String): String =
        segment.replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")

    private fun trimSpans(spans: List<AssTextSpan>): List<AssTextSpan> {
        if (spans.isEmpty()) return emptyList()
        val list = spans.toMutableList()
        while (list.isNotEmpty()) {
            val trimmed = list.first().text.trimStart()
            if (trimmed.isEmpty()) {
                list.removeAt(0)
            } else {
                list[0] = list.first().copy(text = trimmed)
                break
            }
        }
        while (list.isNotEmpty()) {
            val trimmed = list.last().text.trimEnd()
            if (trimmed.isEmpty()) {
                list.removeAt(list.lastIndex)
            } else {
                list[list.lastIndex] = list.last().copy(text = trimmed)
                break
            }
        }
        return list
    }

    private const val TIMESTAMP_FIELDS = 3
    private const val MS_PER_CENTISECOND = 10L

    fun parseTimestampMs(raw: String): Long? {
        val parts = raw.trim().split(":")
        if (parts.size != TIMESTAMP_FIELDS) return null
        val hours = parts[0].toLongOrNull()
        val minutes = parts[1].toLongOrNull()
        val secParts = parts[2].split(".")
        val seconds = secParts.first().toLongOrNull()
        if (hours == null || minutes == null || seconds == null) return null
        val centisRaw = secParts.getOrNull(1).orEmpty().padEnd(2, '0').take(2)
        val centis = centisRaw.toLongOrNull() ?: 0L
        val totalSeconds = hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds
        return totalSeconds * MS_PER_SECOND + centis * MS_PER_CENTISECOND
    }

    private const val RGB_DIGITS = 6
    private const val ARGB_DIGITS = 8
    private const val HEX_RADIX = 16
    private const val ALPHA_CHANNEL = 3

    fun parseAssColor(raw: String): Color? {
        val cleaned = raw.trim()
            .removePrefix("&H")
            .removePrefix("&h")
            .removeSuffix("&")
            .padStart(RGB_DIGITS, '0')
        val value = cleaned.toLongOrNull(HEX_RADIX) ?: return null

        // ASS stores AABBGGRR with inverted alpha.
        fun channel(index: Int) = (value shr (index * Byte.SIZE_BITS)).toUByte().toInt()
        val transparency = if (cleaned.length >= ARGB_DIGITS) channel(ALPHA_CHANNEL) else 0
        return Color(
            red = channel(0),
            green = channel(1),
            blue = channel(2),
            alpha = UByte.MAX_VALUE.toInt() - transparency
        )
    }
}

/**
 * Fast "which cues are visible at time t" lookup for a cue list (anime ASS files can have
 * thousands of cues and are polled ~10x/s): partitions normal dialogue cues from very long
 * sign/watermark cues (> [LONG_CUE_THRESHOLD_MS]) so a single episode-long watermark never
 * degrades binary search to an O(N) scan.
 */
class AssCueIndex(cues: List<AssCue>) {
    private val sortedAll: List<AssCue> = if (cues.zipWithNext().all { (a, b) -> a.startMs <= b.startMs }) {
        cues
    } else {
        cues.sortedBy { it.startMs }
    }
    private val shortCues: List<AssCue>
    private val longCues: List<AssCue>
    private val maxShortDurationMs: Long

    init {
        val shorts = ArrayList<AssCue>(sortedAll.size)
        val longs = ArrayList<AssCue>()
        var maxShort = 0L
        for (cue in sortedAll) {
            val dur = (cue.endMs - cue.startMs).coerceAtLeast(0L)
            if (dur > LONG_CUE_THRESHOLD_MS) {
                longs.add(cue)
            } else {
                shorts.add(cue)
                if (dur > maxShort) maxShort = dur
            }
        }
        shortCues = shorts
        longCues = longs
        maxShortDurationMs = maxShort
    }

    val isEmpty: Boolean get() = sortedAll.isEmpty()

    /** Cues with `startMs <= positionMs <= endMs`, in start order. */
    fun activeAt(positionMs: Long): List<AssCue> {
        if (sortedAll.isEmpty()) return emptyList()
        var result: ArrayList<AssCue>? = null

        if (shortCues.isNotEmpty()) {
            var lo = 0
            var hi = shortCues.size - 1
            var last = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (shortCues[mid].startMs <= positionMs) {
                    last = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (last >= 0) {
                val earliestStart = positionMs - maxShortDurationMs
                var i = last
                while (i >= 0 && shortCues[i].startMs >= earliestStart) {
                    val cue = shortCues[i]
                    if (positionMs <= cue.endMs) {
                        if (result == null) result = ArrayList(2)
                        result.add(cue)
                    }
                    i--
                }
                result?.reverse()
            }
        }

        if (longCues.isNotEmpty()) {
            for (cue in longCues) {
                if (cue.startMs > positionMs) break
                if (positionMs <= cue.endMs) {
                    if (result == null) result = ArrayList(2)
                    result.add(cue)
                }
            }
            if (result != null && result.size > 1 && longCues.isNotEmpty()) {
                result.sortBy { it.startMs }
            }
        }
        return result ?: emptyList()
    }

    private companion object {
        const val LONG_CUE_THRESHOLD_MS = 30_000L
    }
}

@Composable
fun AssSubtitleOverlay(
    cues: List<AssCue>,
    positionMs: Long,
    fontScale: Float,
    backgroundAlpha: Float,
    modifier: Modifier = Modifier,
    textColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    position: SubtitlePosition = SubtitlePosition.BOTTOM
) {
    if (cues.isEmpty()) return
    val activeCues = cues.filter { positionMs in it.startMs..it.endMs }
    AssActiveCuesOverlay(
        activeCues = activeCues,
        fontScale = fontScale,
        backgroundAlpha = backgroundAlpha,
        modifier = modifier,
        textColor = textColor,
        edgeStyle = edgeStyle,
        position = position
    )
}

private data class SubtitleSlot(
    val box: Alignment,
    val horizontal: Alignment.Horizontal,
    val text: TextAlign
)

// ASS alignment follows numeric keypad order, starting at the bottom left.
private val subtitleSlots = listOf(
    SubtitleSlot(Alignment.BottomStart, Alignment.Start, TextAlign.Start),
    SubtitleSlot(Alignment.BottomCenter, Alignment.CenterHorizontally, TextAlign.Center),
    SubtitleSlot(Alignment.BottomEnd, Alignment.End, TextAlign.End),
    SubtitleSlot(Alignment.CenterStart, Alignment.Start, TextAlign.Start),
    SubtitleSlot(Alignment.Center, Alignment.CenterHorizontally, TextAlign.Center),
    SubtitleSlot(Alignment.CenterEnd, Alignment.End, TextAlign.End),
    SubtitleSlot(Alignment.TopStart, Alignment.Start, TextAlign.Start),
    SubtitleSlot(Alignment.TopCenter, Alignment.CenterHorizontally, TextAlign.Center),
    SubtitleSlot(Alignment.TopEnd, Alignment.End, TextAlign.End)
)

/**
 * Renders already-resolved active cues (see [AssCueIndex]), stacking simultaneous cues that share
 * an alignment (`\an1`..`\an9`) cleanly in a [Column] instead of overlapping on identical pixels.
 */
@Composable
fun AssActiveCuesOverlay(
    activeCues: List<AssCue>,
    fontScale: Float,
    backgroundAlpha: Float,
    modifier: Modifier = Modifier,
    textColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    position: SubtitlePosition = SubtitlePosition.BOTTOM
) {
    if (activeCues.isEmpty()) return

    val bottomPadding = when (position) {
        SubtitlePosition.BOTTOM -> 36.dp
        SubtitlePosition.RAISED -> 84.dp
        SubtitlePosition.HIGH -> 132.dp
    }
    val defaultUserColor = Color(textColor.argb)
    val grouped = remember(activeCues) { activeCues.groupBy { it.alignment.coerceIn(1, subtitleSlots.size) } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = bottomPadding)
    ) {
        grouped.forEach { (alignCode, cuesForSlot) ->
            val slot = subtitleSlots[alignCode - 1]
            Column(
                modifier = Modifier.align(slot.box),
                horizontalAlignment = slot.horizontal,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                cuesForSlot.forEach { cue ->
                    AssCueText(
                        cue = cue,
                        textAlign = slot.text,
                        fontScale = fontScale,
                        backgroundAlpha = backgroundAlpha,
                        defaultUserColor = defaultUserColor,
                        edgeStyle = edgeStyle
                    )
                }
            }
        }
    }
}

@Composable
private fun AssCueText(
    cue: AssCue,
    textAlign: TextAlign,
    fontScale: Float,
    backgroundAlpha: Float,
    defaultUserColor: Color,
    edgeStyle: SubtitleEdgeStyle
) {
    val shadow = when (edgeStyle) {
        SubtitleEdgeStyle.NONE -> null
        SubtitleEdgeStyle.OUTLINE -> Shadow(
            color = Color.Black.copy(alpha = 0.95f),
            offset = Offset(1.5f, 1.5f),
            blurRadius = 3f
        )
        SubtitleEdgeStyle.DROP_SHADOW -> Shadow(
            color = Color.Black.copy(alpha = 0.85f),
            offset = Offset(3f, 3f),
            blurRadius = 5f
        )
        SubtitleEdgeStyle.RAISED -> Shadow(
            color = Color.Black.copy(alpha = 0.9f),
            offset = Offset(0f, 2f),
            blurRadius = 2f
        )
    }

    val annotated = remember(cue, defaultUserColor) {
        buildAnnotatedString {
            if (cue.spans.isEmpty()) {
                val color = if (cue.primaryColor == Color.White) defaultUserColor else cue.primaryColor
                withStyle(
                    SpanStyle(
                        color = color,
                        fontWeight = if (cue.isBold) FontWeight.Bold else FontWeight.SemiBold,
                        fontStyle = if (cue.isItalic) FontStyle.Italic else FontStyle.Normal
                    )
                ) {
                    append(cue.text)
                }
            } else {
                cue.spans.forEach { span ->
                    val color = if (span.usesDefaultColor) defaultUserColor else span.color
                    withStyle(
                        SpanStyle(
                            color = color,
                            fontWeight = if (span.isBold) FontWeight.Bold else FontWeight.SemiBold,
                            fontStyle = if (span.isItalic) FontStyle.Italic else FontStyle.Normal
                        )
                    ) {
                        append(span.text)
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .background(
                color = Color.Black.copy(alpha = backgroundAlpha.coerceIn(0f, 1f)),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = annotated,
            textAlign = textAlign,
            fontSize = (22f * fontScale.coerceIn(0.6f, 2.0f)).sp,
            style = TextStyle(shadow = shadow)
        )
    }
}
