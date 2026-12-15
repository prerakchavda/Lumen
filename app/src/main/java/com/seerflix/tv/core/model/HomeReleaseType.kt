package com.seerflix.tv.core.model

/** Canonical release badge prefixes shared by discovery and formatting. */
enum class HomeReleaseType(val badgePrefix: String) {
    DIGITAL("Digital"),
    PHYSICAL("DVD / Blu-ray"),
    TV("TV")
}
