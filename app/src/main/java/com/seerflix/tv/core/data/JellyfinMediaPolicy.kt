package com.seerflix.tv.core.data

import com.seerflix.tv.core.network.JellyfinMediaStreamDto

/** Provider-specific stream badges and video-library classification. */
internal object JellyfinMediaPolicy {
    fun extractMediaBadges(streams: List<JellyfinMediaStreamDto>): List<String> {
        if (streams.isEmpty()) return emptyList()
        val badges = linkedSetOf<String>()

        val videoStreams = streams.filter { it.type.equals("Video", ignoreCase = true) }
        val audioStreams = streams.filter { it.type.equals("Audio", ignoreCase = true) }
        val subtitleStreams = streams.filter { it.type.equals("Subtitle", ignoreCase = true) }

        val primaryVideo = videoStreams.firstOrNull()
        if (primaryVideo != null) {
            if ((primaryVideo.width ?: 0) >= 3800 || (primaryVideo.height ?: 0) >= 2000) {
                badges += "4K"
            } else if ((primaryVideo.width ?: 0) >= 1900 || (primaryVideo.height ?: 0) >= 1000) {
                badges += "HD"
            }
            val rangeType = primaryVideo.videoRangeType.orEmpty()
            val range = primaryVideo.videoRange.orEmpty()
            when {
                rangeType.contains("DOVI", ignoreCase = true) ||
                    rangeType.contains("Dolby", ignoreCase = true) -> badges += "Dolby Vision"
                rangeType.contains("HDR10Plus", ignoreCase = true) -> badges += "HDR10+"
                rangeType.contains("HDR10", ignoreCase = true) -> badges += "HDR10"
                range.equals("HDR", ignoreCase = true) || rangeType.equals("HLG", ignoreCase = true) ->
                    badges += "HDR"
            }
        }

        val hasAtmos = audioStreams.any {
            it.audioSpatialFormat.orEmpty().contains("Atmos", ignoreCase = true) ||
                it.displayTitle.orEmpty().contains("Atmos", ignoreCase = true)
        }
        if (hasAtmos) {
            badges += "Dolby Atmos"
        } else {
            val maxChannels = audioStreams.maxOfOrNull { it.channels ?: 0 } ?: 0
            if (maxChannels >= 8) {
                badges += "7.1"
            } else if (maxChannels >= 6) badges += "5.1"
        }

        if (subtitleStreams.any {
                it.isHearingImpaired || it.displayTitle.orEmpty().contains("SDH", ignoreCase = true)
            }
        ) {
            badges += "CC"
        } else if (subtitleStreams.isNotEmpty()) {
            badges += "Subtitles"
        }

        val hasAudioDesc = audioStreams.any {
            val descText = "${it.title.orEmpty()} ${it.displayTitle.orEmpty()}"
            descText.contains("Audio Description", ignoreCase = true) ||
                descText.contains("Descriptive", ignoreCase = true)
        }
        if (hasAudioDesc) {
            badges += "AD"
        }

        return badges.toList()
    }

    /** Non-video Jellyfin collectionTypes excluded to keep Lumen strictly video-focused. */
    private val VIDEO_LIBRARY_EXCLUDED_TYPES = setOf(
        "music",
        "photos",
        "books",
        "audiobooks",
        "boxsets",
        "playlists",
        "livetv",
        "trailers"
    )

    fun isVideoCapableLibrary(collectionType: String?): Boolean {
        val normalized = collectionType?.trim()?.lowercase() ?: return true
        return normalized !in VIDEO_LIBRARY_EXCLUDED_TYPES
    }

    fun includeTypesForCollectionType(collectionType: String?, folderMode: Boolean = false): String {
        return when (collectionType?.trim()?.lowercase()) {
            "movies" -> if (folderMode) "Movie,Video,Folder" else "Movie"
            "tvshows" -> if (folderMode) "Series,Folder" else "Series"
            "homevideos", "musicvideos" -> if (folderMode) "Video,Movie,MusicVideo,Folder" else "Video,Movie,MusicVideo"
            else -> if (folderMode) "Video,Movie,Series,MusicVideo,Folder" else "Video,Movie,Series,MusicVideo"
        }
    }
}
