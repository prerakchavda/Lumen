package com.seerflix.tv.core.iptv

data class SourceHit(
    val title: String,
    val channelId: String? = null,
    val seriesId: Long? = null,
    val playable: IptvPlayable? = null
)
