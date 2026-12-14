package com.seerflix.tv.feature.iptv

import org.junit.Assert.assertEquals
import org.junit.Test

class IptvSearchTest {

    @Test
    fun `search form ignores case and accents`() {
        assertEquals("cafe tv", IptvViewModel.searchForm("Café TV"))
        assertEquals("telemundo espana", IptvViewModel.searchForm("TELEMUNDO España"))
    }
}
