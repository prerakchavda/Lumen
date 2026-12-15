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

    fun parse(rawContent: String): List<AssCue> {
        if (rawContent.isBlank()) return emptyList()
        val styles = mutableMapOf<String, AssStyleSpec>()
        val cues = mutableListOf<AssCue>()

        var section = ""
        var styleFormat = emptyList<String>()
        var eventFormat = emptyList<String>()

        rawContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";")) return@forEach

            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.lowercase()
                return@forEach
            }

            when (section) {
                "[v4+ styles]", "[v4 styles]" -> {
                    when {
                        line.startsWith("Format:", ignoreCase = true) -> {
                            styleFormat = line.substringAfter(":")
                                .split(",")
                                .map { it.trim().lowercase() }
                        }
                        line.startsWith("Style:", ignoreCase = true) -> {
                            val values = line.substringAfter(":").split(",").map { it.trim() }
                            val nameIdx = styleFormat.indexOf("name").takeIf { it >= 0 } ?: 0
                            val name = values.getOrNull(nameIdx)?.takeIf { it.isNotBlank() } ?: return@forEach
                            val alignIdx = styleFormat.indexOf("alignment")
                            val colorIdx = styleFormat.indexOf("primarycolour")
                            val boldIdx = styleFormat.indexOf("bold")
                            val italicIdx = styleFormat.indexOf("italic")

                            styles[name] = AssStyleSpec(
                                name = name,
                                alignment = alignIdx.takeIf { it >= 0 }
                                    ?.let { values.getOrNull(it)?.toIntOrNull() }
                                    ?: 2,
                                primaryColor = colorIdx.takeIf { it >= 0 }
                                    ?.let { values.getOrNull(it)?.let(::parseAssColor) }
                                    ?: Color.White,
                                bold = boldIdx.takeIf { it >= 0 }
                                    ?.let { values.getOrNull(it) == "-1" || values.getOrNull(it) == "1" }
                                    ?: false,
                                italic = italicIdx.takeIf { it >= 0 }
                                    ?.let { values.getOrNull(it) == "-1" || values.getOrNull(it) == "1" }
                                    ?: false
                            )
                        }
                    }
                }
                "[events]" -> {
                    when {
                        line.startsWith("Format:", ignoreCase = true) -> {
                            eventFormat = line.substringAfter(":")
                                .split(",")
                                .map { it.trim().lowercase() }
                        }
                        line.startsWith("Dialogue:", ignoreCase = true) -> {
                            val fieldCount = if (eventFormat.isNotEmpty()) eventFormat.size else 10
                            val values = line.substringAfter(":").trimStart().split(",", limit = fieldCount)
                            val startIdx = eventFormat.indexOf("start").takeIf { it >= 0 } ?: 1
                            val endIdx = eventFormat.indexOf("end").takeIf { it >= 0 } ?: 2
                            val styleIdx = eventFormat.indexOf("style").takeIf { it >= 0 } ?: 3
                            val textIdx = eventFormat.indexOf("text").takeIf { it >= 0 } ?: (fieldCount - 1)

                            val startMs = parseTimestampMs(values.getOrNull(startIdx).orEmpty()) ?: return@forEach
                            val endMs = parseTimestampMs(values.getOrNull(endIdx).orEmpty()) ?: return@forEach
                            if (endMs <= startMs) return@forEach

                            val styleName = values.getOrNull(styleIdx)?.trim().orEmpty()
                            val styleSpec = styles[styleName] ?: AssStyleSpec(name = styleName)
                            val rawText = values.getOrNull(textIdx).orEmpty()

                            var alignment = styleSpec.alignment
                            var color = styleSpec.primaryColor
                            var usesDefaultColor = styleSpec.primaryColor == Color.White
                            var isBold = styleSpec.bold
                            var isItalic = styleSpec.italic
                            var drawingMode = false

                            // Parse sequentially so inline overrides ({\i1}word{\i0}) only apply to
                            // their span and \p1..\pN vector drawing commands are dropped instead of
                            // rendering coordinate strings on screen.
                            val parsedSpans = mutableListOf<AssTextSpan>()
                            var cursor = 0
                            tagBlockRegex.findAll(rawText).forEach { match ->
                                if (match.range.first > cursor && !drawingMode) {
                                    val segment = unescapeAssText(rawText.substring(cursor, match.range.first))
                                    if (segment.isNotEmpty()) {
                                        parsedSpans += AssTextSpan(
                                            text = segment,
                                            color = color,
                                            isBold = isBold,
                                            isItalic = isItalic,
                                            usesDefaultColor = usesDefaultColor
                                        )
                                    }
                                }
                                val block = match.groupValues[1]
                                resetRegex.find(block)?.let { resetMatch ->
                                    val resetName = resetMatch.groupValues[1].trim()
                                    val target = styles[resetName] ?: styleSpec
                                    color = target.primaryColor
                                    usesDefaultColor = target.primaryColor == Color.White
                                    isBold = target.bold
                                    isItalic = target.italic
                                }
                                alignmentRegex.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                                    alignment = it
                                }
                                colorRegex.find(block)?.groupValues?.getOrNull(1)?.let { hex ->
                                    parseAssColor("&H$hex&")?.let { parsed ->
                                        color = parsed
                                        usesDefaultColor = false
                                    }
                                }
                                boldRegex.find(block)?.groupValues?.getOrNull(1)?.let {
                                    isBold = it == "1"
                                }
                                italicRegex.find(block)?.groupValues?.getOrNull(1)?.let {
                                    isItalic = it == "1"
                                }
                                drawingRegex.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { p ->
                                    drawingMode = p > 0
                                }
                                cursor = match.range.last + 1
                            }
                            if (cursor < rawText.length && !drawingMode) {
                                val tail = unescapeAssText(rawText.substring(cursor))
                                if (tail.isNotEmpty()) {
                                    parsedSpans += AssTextSpan(
                                        text = tail,
                                        color = color,
                                        isBold = isBold,
                                        isItalic = isItalic,
                                        usesDefaultColor = usesDefaultColor
                                    )
                                }
                            }

                            val trimmedSpans = trimSpans(parsedSpans)
                            val cleanText = trimmedSpans.joinToString("") { it.text }.trim()
                            if (cleanText.isNotEmpty()) {
                                val firstSpan = trimmedSpans.first()
                                cues += AssCue(
                                    startMs = startMs,
                                    endMs = endMs,
                                    text = cleanText,
                                    alignment = alignment.coerceIn(1, 9),
                                    primaryColor = firstSpan.color,
                                    isBold = firstSpan.isBold,
                                    isItalic = firstSpan.isItalic,
                                    spans = trimmedSpans
                                )
                            }
                        }
                    }
                }
            }
        }
        return cues.sortedBy { it.startMs }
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

    fun parseTimestampMs(raw: String): Long? {
        val trimmed = raw.trim()
        val parts = trimmed.split(":")
        if (parts.size != 3) return null
        val hours = parts[0].toLongOrNull() ?: return null
        val minutes = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split(".")
        val seconds = secParts.getOrNull(0)?.toLongOrNull() ?: return null
        val centisRaw = secParts.getOrNull(1).orEmpty().padEnd(2, '0').take(2)
        val centis = centisRaw.toLongOrNull() ?: 0L
        return (hours * 3600L + minutes * 60L + seconds) * 1000L + centis * 10L
    }

    fun parseAssColor(raw: String): Color? {
        val cleaned = raw.trim()
            .removePrefix("&H")
            .removePrefix("&h")
            .removeSuffix("&")
            .padStart(6, '0')
        val value = cleaned.toLongOrNull(16) ?: return null
        // ASS colors are &HAABBGGRR (00 alpha = opaque, FF alpha = transparent)
        val b = ((value shr 16) and 0xFF).toInt()
        val g = ((value shr 8) and 0xFF).toInt()
        val r = (value and 0xFF).toInt()
        val aByte = if (cleaned.length >= 8) ((value shr 24) and 0xFF).toInt() else 0
        val alpha = 255 - aByte
        return Color(red = r, green = g, blue = b, alpha = alpha.coerceIn(0, 255))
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
    val grouped = remember(activeCues) { activeCues.groupBy { it.alignment.coerceIn(1, 9) } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = bottomPadding)
    ) {
        grouped.forEach { (alignCode, cuesForSlot) ->
            val boxAlignment = when (alignCode) {
                1 -> Alignment.BottomStart
                2 -> Alignment.BottomCenter
                3 -> Alignment.BottomEnd
                4 -> Alignment.CenterStart
                5 -> Alignment.Center
                6 -> Alignment.CenterEnd
                7 -> Alignment.TopStart
                8 -> Alignment.TopCenter
                9 -> Alignment.TopEnd
                else -> Alignment.BottomCenter
            }
            val horizontalAlign = when (alignCode) {
                1, 4, 7 -> Alignment.Start
                3, 6, 9 -> Alignment.End
                else -> Alignment.CenterHorizontally
            }
            val textAlign = when (alignCode) {
                1, 4, 7 -> TextAlign.Start
                3, 6, 9 -> TextAlign.End
                else -> TextAlign.Center
            }
            Column(
                modifier = Modifier.align(boxAlignment),
                horizontalAlignment = horizontalAlign,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                cuesForSlot.forEach { cue ->
                    AssCueText(
                        cue = cue,
                        textAlign = textAlign,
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
