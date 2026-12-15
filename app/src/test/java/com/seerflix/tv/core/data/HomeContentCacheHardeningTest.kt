package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeContentCacheHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val baseProfile = UserProfile(
        id = "p1",
        name = "Alex",
        jellyfinUserId = "u1",
        jellyfinToken = "t1",
        uiLanguage = "en",
        personalizedRowOrder = true
    )

    @Test
    fun `cache key isolates uiLanguage and personalizedRowOrder`() {
        val enKey = HomeContentCache.keyFor(baseProfile, "HOME", "ALL", "ALL", true, "http://home.local:8096", "", "en")
        val esKey = HomeContentCache.keyFor(
            baseProfile.copy(uiLanguage = "es"),
            "HOME",
            "ALL",
            "ALL",
            true,
            "http://home.local:8096",
            "",
            "en"
        )
        val staticOrderKey = HomeContentCache.keyFor(
            baseProfile.copy(personalizedRowOrder = false),
            "HOME",
            "ALL",
            "ALL",
            true,
            "http://home.local:8096",
            "",
            "en"
        )

        assertNotEquals(enKey.raw, esKey.raw)
        assertNotEquals(enKey.raw, staticOrderKey.raw)
    }

    @Test
    fun `cache expires entries older than maxAgeMs`() {
        val dir = tempFolder.newFolder("ttl_cache")
        val cache = HomeContentCache { dir }
        val key = HomeContentCache.keyFor(baseProfile, "HOME", "ALL", "ALL", true, "http://home.local:8096", "", "en")
        val row = CatalogRow(
            id = "r1",
            title = "Trending",
            style = RowStyle.POSTER,
            items = listOf(
                UnifiedMediaItem(
                    id = "m1",
                    title = "Dune",
                    mediaType = MediaType.MOVIE,
                    hdStatus = AvailabilityTier.AVAILABLE,
                    posterUrl = "http://home.local:8096/Items/1/Images/Primary"
                )
            )
        )

        cache.write(key, listOf(row), "http://home.local:8096")
        assertNotNull(cache.read(key, "http://home.local:8096", maxAgeMs = 60_000L))
        // Entries older than maxAgeMs are dropped (maxAgeMs <= 0 means "never expire").
        Thread.sleep(20L)
        assertNull(cache.read(key, "http://home.local:8096", maxAgeMs = 1L))
    }

    @Test
    fun `cache rebases extra secondary server image URLs when server switches LAN to remote`() {
        val dir = tempFolder.newFolder("extra_rebase_cache")
        val cache = HomeContentCache { dir }
        val key = HomeContentCache.keyFor(baseProfile, "HOME", "ALL", "ALL", true, "http://home.local:8096", "", "en")
        val row = CatalogRow(
            id = "r1",
            title = "Library",
            style = RowStyle.POSTER,
            items = listOf(
                UnifiedMediaItem(
                    id = "srv2:m99",
                    title = "Interstellar",
                    mediaType = MediaType.MOVIE,
                    hdStatus = AvailabilityTier.AVAILABLE,
                    posterUrl = "http://192.168.1.50:8096/Items/99/Images/Primary",
                    backdropUrl = "http://192.168.1.50:8096/Items/99/Images/Backdrop"
                )
            )
        )

        cache.write(
            key = key,
            rows = listOf(row),
            jellyfinBase = "http://192.168.1.10:8096",
            extraServerBases = mapOf("srv2" to "http://192.168.1.50:8096")
        )

        val freshReader = HomeContentCache { dir }
        val restored = freshReader.read(
            key = key,
            currentJellyfinBase = "https://home.example.com",
            extraServerBases = mapOf("srv2" to "https://srv2.example.com")
        )
        assertNotNull(restored)
        val item = restored!!.first().items.first()
        assertEquals("https://srv2.example.com/Items/99/Images/Primary", item.posterUrl)
        assertEquals("https://srv2.example.com/Items/99/Images/Backdrop", item.backdropUrl)
    }
}
