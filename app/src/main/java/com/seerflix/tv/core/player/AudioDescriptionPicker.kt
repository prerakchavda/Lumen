package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.TrackOption

/**
 * Finds audio-description (described video) tracks. Jellyfin has no flag for them, so they are
 * recognised by their title, which Jellyfin includes in the track's display title
 * (e.g. "Audio Description - English - AAC - Stereo").
 */
object AudioDescriptionPicker {
    private val phrases = listOf(
        "audio description", "audio-description", "audiodescription", "audio described",
        "descriptive", "described video", "video description", "visually impaired", "visual impaired",
        "audiodescripción", "audiodescripcion", "audiodescrizione", "audiodeskription", "hörfilm",
        "audiodescriptie", "音声解説", "解説音声"
    )

    /** "AD" as its own token (upper case), e.g. "English AD", "[AD]", "Stereo (AD)". */
    private val adToken = Regex("""(^|[\s\[(\-_|/])AD($|[\s\])\-_|/])""")

    fun isAudioDescription(track: TrackOption): Boolean {
        val label = track.label
        val lower = label.lowercase()
        return phrases.any { lower.contains(it) } || adToken.containsMatchIn(label)
    }

    /**
     * The audio-description track to play, or null. It must be in [preferredLang] (or, without one,
     * the language of the default track), so turning this on never switches the spoken language.
     * An untagged description track is used only when no tagged one matches.
     */
    fun pick(tracks: List<TrackOption>, preferredLang: String?): TrackOption? {
        val described = tracks.filter(::isAudioDescription)
        if (described.isEmpty()) return null
        val mainLang = preferredLang?.takeIf { it.isNotBlank() }
            ?: tracks.firstOrNull { it.isDefault && !isAudioDescription(it) }?.language
            ?: tracks.firstOrNull { !isAudioDescription(it) }?.language
        if (mainLang.isNullOrBlank()) return described.first()
        return described.firstOrNull { SubtitleTrackSelector.languagesMatch(it.language, mainLang) }
            ?: described.firstOrNull { it.language.isNullOrBlank() || it.language.equals("und", ignoreCase = true) }
    }
}
