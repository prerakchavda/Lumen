package com.seerflix.lumen.proxy.release

import kotlinx.serialization.Serializable

@Serializable
enum class VideoCodec { H264, HEVC, AV1, UNKNOWN }

@Serializable
enum class Container { MP4, MKV, OTHER }

/** What can be read from a release / file name. */
data class ReleaseInfo(
    /** Vertical resolution (2160, 1080, 720, 480), or null when the name doesn't say. */
    val resolution: Int?,
    val isRemux: Boolean,
    val codec: VideoCodec,
    val is10Bit: Boolean,
    val isHdr: Boolean,
    /** Lower-case audio tag (aac, eac3, ac3, dts, truehd, flac, opus), or null. */
    val audio: String?,
    val isDiscImage: Boolean,
    val isLowQualitySource: Boolean
)

object ReleaseParser {
    private val UHD = Regex("""(?i)(?<![a-z0-9])(2160p|4k|uhd)(?![a-z0-9])""")
    private val FHD = Regex("""(?i)(?<![a-z0-9])1080[pi](?![a-z0-9])""")
    private val HD = Regex("""(?i)(?<![a-z0-9])720p(?![a-z0-9])""")
    private val SD = Regex("""(?i)(?<![a-z0-9])(480p|576p|360p)(?![a-z0-9])""")
    private val REMUX = Regex("""(?i)(?<![a-z0-9])remux(?![a-z0-9])""")
    private val H264 = Regex("""(?i)(?<![a-z0-9])(x264|h\.?264|avc)(?![a-z0-9])""")
    private val HEVC = Regex("""(?i)(?<![a-z0-9])(x265|h\.?265|hevc)(?![a-z0-9])""")
    private val AV1 = Regex("""(?i)(?<![a-z0-9])av1(?![a-z0-9])""")
    private val TEN_BIT = Regex("""(?i)(10[ .-]?bit|hi10p?)""")
    private val HDR = Regex("""(?i)(?<![a-z0-9])(hdr(10\+?)?|dv|dovi|dolby[ .-]?vision)(?![a-z0-9])""")
    private val DISC = Regex("""(?i)(?<![a-z0-9])(bdmv|iso|complete[ .-]?blu-?ray|bd(25|50|66|100))(?![a-z0-9])""")
    private val LOW_SOURCE = Regex("""(?i)(?<![a-z0-9])(cam|camrip|hdcam|ts|telesync|hdts|tc|telecine|scr|screener)(?![a-z0-9])""")
    private val AUDIO = listOf(
        "truehd" to Regex("""(?i)(?<![a-z0-9])truehd(?![a-z0-9])"""),
        "dts" to Regex("""(?i)(?<![a-z0-9])dts(-?hd|-?x|-?ma)?(?![a-z0-9])"""),
        "eac3" to Regex("""(?i)(?<![a-z0-9])(e-?ac-?3|ddp|dd\+|ddp?5\.1|ddp?2\.0)"""),
        "ac3" to Regex("""(?i)(?<![a-z0-9])(ac-?3|dd5\.1|dd2\.0)(?![a-z0-9])"""),
        "aac" to Regex("""(?i)(?<![a-z0-9])aac(2\.0|5\.1)?(?![a-z0-9])"""),
        "flac" to Regex("""(?i)(?<![a-z0-9])flac(?![a-z0-9])"""),
        "opus" to Regex("""(?i)(?<![a-z0-9])opus(?![a-z0-9])""")
    )

    fun parse(name: String): ReleaseInfo {
        val resolution = when {
            UHD.containsMatchIn(name) -> 2160
            FHD.containsMatchIn(name) -> 1080
            HD.containsMatchIn(name) -> 720
            SD.containsMatchIn(name) -> 480
            else -> null
        }
        val codec = when {
            H264.containsMatchIn(name) -> VideoCodec.H264
            HEVC.containsMatchIn(name) -> VideoCodec.HEVC
            AV1.containsMatchIn(name) -> VideoCodec.AV1
            else -> VideoCodec.UNKNOWN
        }
        return ReleaseInfo(
            resolution = resolution,
            isRemux = REMUX.containsMatchIn(name),
            codec = codec,
            is10Bit = TEN_BIT.containsMatchIn(name),
            isHdr = HDR.containsMatchIn(name),
            audio = AUDIO.firstOrNull { (_, re) -> re.containsMatchIn(name) }?.first,
            isDiscImage = DISC.containsMatchIn(name),
            isLowQualitySource = LOW_SOURCE.containsMatchIn(name)
        )
    }

    fun containerOf(fileName: String): Container = when (fileName.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> Container.MP4
        "mkv" -> Container.MKV
        else -> Container.OTHER
    }

    private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "avi", "webm", "ts", "m2ts", "mov")

    fun isVideoFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext !in VIDEO_EXTENSIONS) return false
        val base = fileName.substringAfterLast('/').lowercase()
        // Samples and trailers that ship inside episode packs.
        return !Regex("""(?<![a-z0-9])(sample|trailer)(?![a-z0-9])""").containsMatchIn(base)
    }
}
