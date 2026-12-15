package com.seerflix.tv.core.iptv

import java.text.Normalizer
import java.util.Calendar

/**
 * Reads the title and year out of a provider's movie / show name, which usually carries tags:
 * `EN - The Batman (2022) [4K]`, `|UK| Line of Duty`, `Dune: Part Two 2024 FHD`. Used to find the
 * title on TMDB when the panel doesn't send an id, and to find an IPTV copy of a TMDB title.
 */
object IptvTitles {

    data class Parsed(
        /** Name with the tags and year removed, as written ("The Batman"). */
        val title: String,
        val year: Int?,
        /** The year was a bare trailing number ("Wonder Woman 1984"): it may belong to the title. */
        val yearMayBeTitle: Boolean = false
    )

    /**
     * Language / region / quality tags providers put in front of or after names. Matched case
     * sensitively: providers write them in capitals, and "Let Me In" or "It: Chapter Two" must survive.
     */
    private val TAGS = setOf(
        "EN", "ENG", "US", "USA", "UK", "GB", "CA", "AU", "IE", "NZ", "FR", "DE", "GER", "ES", "SP", "IT", "PT", "BR",
        "NL",
        "BE",
        "AR",
        "TR",
        "PL",
        "RU",
        "IN",
        "HI",
        "IR",
        "PK",
        "SE",
        "NO",
        "DK",
        "FI",
        "GR",
        "RO",
        "HU",
        "CZ",
        "AL",
        "EX", "YU", "LAT", "LATAM", "MX", "KR", "JP", "CN", "PH", "AF", "EU", "INT", "MULTI", "MULTISUB", "VOST",
        "VOSTFR", "VF", "VO", "SUB", "SUBS", "DUB", "DUAL", "4K", "UHD", "FHD", "HD", "SD", "HDR", "HEVC", "H265",
        "X265",
        "1080P",
        "720P",
        "2160P",
        "1080p",
        "720p",
        "2160p",
        "x265",
        "NF",
        "NETFLIX",
        "AMZ",
        "DSNP",
        "ATVP",
        "VIP"
    )

    private val TAG_ALT = TAGS.joinToString("|") { Regex.escape(it) }

    /** `EN - `, `EN: `, `|EN| `, `[EN] `, `(EN) `, `EN| ` at the start. */
    private val LEADING_TAG = Regex(
        """^\s*(?:[\[(|]\s*(?:$TAG_ALT)(?:[\s/+-]+(?:$TAG_ALT))*\s*[\])|]\s*[-:|]?""" +
            """|(?:$TAG_ALT)(?:[\s/+-]+(?:$TAG_ALT))*\s*[-:|])\s*"""
    )

    /** Tags at the end: `[4K]`, `(MULTI)`, ` 4K`, ` - FHD`, `|EN|`. */
    private val TRAILING_TAG = Regex(
        """\s*(?:[\[(|]\s*(?:$TAG_ALT)(?:[\s/+-]+(?:$TAG_ALT))*\s*[\])|]|[-|]?\s+(?:$TAG_ALT))\s*$"""
    )
    private val BRACKETED_YEAR = Regex("""[\[(]\s*((?:19|20)\d{2})\s*[\])]""")
    private val TRAILING_YEAR = Regex("""(?:\s+[-–|]\s*|\s+)((?:19|20)\d{2})\s*$""")
    private val ANY_BRACKETS = Regex("""\s*[\[(][^\])]*[\])]\s*""")
    private val EDGE_PUNCT = Regex("""^[\s\-–|:.,]+|[\s\-–|:.,]+$""")

    fun parse(raw: String): Parsed {
        var s = raw.replace(' ', ' ').trim()
        repeat(4) {
            val next = LEADING_TAG.replaceFirst(s, "")
            if (next == s) return@repeat
            s = next
        }
        var year: Int? = null
        var yearMayBeTitle = false
        val bracketed = BRACKETED_YEAR.findAll(s).lastOrNull()
        if (bracketed != null && bracketed.range.first > 0) {
            year = bracketed.groupValues[1].toInt()
            s = s.substring(0, bracketed.range.first)
        }
        s = stripTrailingTags(s)
        s = ANY_BRACKETS.replace(s, " ").trim()
        s = stripTrailingTags(s)
        if (year == null) {
            TRAILING_YEAR.find(s)?.let { m ->
                val y = m.groupValues[1].toInt()
                if (m.range.first > 0 && y <= maxYear()) {
                    year = y
                    yearMayBeTitle = true
                    s = s.substring(0, m.range.first)
                }
            }
        }
        s = EDGE_PUNCT.replace(s, "").replace(Regex("\\s+"), " ")
        if (s.isBlank()) return Parsed(raw.trim(), null)
        return Parsed(s, year?.takeIf { it <= maxYear() }, yearMayBeTitle)
    }

    private fun stripTrailingTags(input: String): String {
        var s = input.trim()
        repeat(4) {
            val next = TRAILING_TAG.replaceFirst(s, "").trim()
            if (next == s || next.isBlank()) return s
            s = next
        }
        return s
    }

    private val DIACRITICS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    /** Comparable form: lower case, no accents or punctuation, `&` = `and`, no leading "the". */
    fun normalize(title: String): String {
        val folded = DIACRITICS.replace(Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD), "")
            .replace("&", " and ")
            .replace("'", "")
            .replace("’", "")
        return NON_ALNUM.replace(folded, " ").trim().removePrefix("the ").trim()
    }

    /** Year from a date like `2022-03-04` or `2022`. */
    fun yearOf(date: String?): Int? =
        date?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1880..maxYear() }

    private fun maxYear(): Int = Calendar.getInstance().get(Calendar.YEAR) + 2
}
