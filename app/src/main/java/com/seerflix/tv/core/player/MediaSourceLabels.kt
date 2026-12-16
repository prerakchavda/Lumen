package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinMediaStreamDto

// Allow for cropped or anamorphic sources, which may only meet one threshold.
private const val UHD_WIDTH = 3800
private const val UHD_HEIGHT = 2000
private const val FULL_HD_WIDTH = 1900
private const val FULL_HD_HEIGHT = 1000
private const val HD_WIDTH = 1200
private const val HD_HEIGHT = 700
private const val SURROUND_71 = 8
private const val SURROUND_51 = 6

private fun JellyfinMediaStreamDto.resolutionLabel(): String? = when {
    (width ?: 0) >= UHD_WIDTH || (height ?: 0) >= UHD_HEIGHT -> "4K"
    (width ?: 0) >= FULL_HD_WIDTH || (height ?: 0) >= FULL_HD_HEIGHT -> "1080p"
    (width ?: 0) >= HD_WIDTH || (height ?: 0) >= HD_HEIGHT -> "720p"
    height != null -> "${height}p"
    else -> null
}

internal fun JellyfinMediaSourceDto.asMediaSourceOption(): MediaSourceOption {
    val video = mediaStreams.firstOrNull { it.type.equals("Video", ignoreCase = true) }
    val audio = mediaStreams.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
    val audioLabel = audio?.let { a ->
        val ch = when (a.channels) {
            SURROUND_71 -> "7.1"
            SURROUND_51 -> "5.1"
            2 -> "2.0"
            else -> null
        }
        listOfNotNull(a.codec?.uppercase(), ch).joinToString(" ").ifBlank { null }
    }
    return MediaSourceOption(
        id = id,
        name = name ?: container?.uppercase() ?: id,
        container = container,
        bitrate = bitrate,
        resolutionLabel = video?.resolutionLabel(),
        videoCodec = video?.codec?.uppercase(),
        audioSummary = audioLabel
    )
}
