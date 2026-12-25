package com.seerflix.tv.release

import com.seerflix.tv.core.model.ArrQualityProfile
import com.seerflix.tv.core.model.ArrServerOption
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.network.SeerrCallIdentity
import com.seerflix.tv.core.network.SeerrKeyMode
import com.seerflix.tv.core.network.isSafeToRetryElsewhere
import com.seerflix.tv.core.network.seerrKeyMode
import com.seerflix.tv.feature.home.mergeRowOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseOneFixesTest {

    @Test
    fun `Seerr calls act as the profile's own Seerr user when it is known`() {
        assertEquals(
            SeerrKeyMode.AsUser(7),
            seerrKeyMode(SeerrCallIdentity(null, hasApiKey = true, seerrUserId = 7, profileRestricted = false))
        )
        assertEquals(
            SeerrKeyMode.AsUser(7),
            seerrKeyMode(SeerrCallIdentity(null, hasApiKey = true, seerrUserId = 7, profileRestricted = true))
        )
    }

    @Test
    fun `restricted profiles never write as the Seerr admin`() {
        assertEquals(
            SeerrKeyMode.NONE,
            seerrKeyMode(SeerrCallIdentity(null, true, null, profileRestricted = true, isWrite = true))
        )
        // Browsing (discover rows, search, details) keeps working.
        assertEquals(
            SeerrKeyMode.ADMIN,
            seerrKeyMode(SeerrCallIdentity(null, true, null, profileRestricted = true, isWrite = false))
        )
        assertEquals(
            SeerrKeyMode.ADMIN,
            seerrKeyMode(SeerrCallIdentity(null, hasApiKey = true, seerrUserId = null, profileRestricted = false))
        )
        // A Kids profile flagged admin is still restricted.
        assertEquals(
            SeerrKeyMode.AsUser(3),
            seerrKeyMode(
                SeerrCallIdentity(null, true, 3, profileRestricted = true, profileIsAdmin = true, isWrite = true)
            )
        )
    }

    @Test
    fun `the Jellyfin admin keeps managing requests as the Seerr admin`() {
        assertEquals(
            SeerrKeyMode.ADMIN,
            seerrKeyMode(
                SeerrCallIdentity(null, true, 5, profileRestricted = false, profileIsAdmin = true, isWrite = true)
            )
        )
    }

    @Test
    fun `session-only and admin markers override the profile identity`() {
        assertEquals(
            SeerrKeyMode.NONE,
            seerrKeyMode(SeerrCallIdentity("1", hasApiKey = true, seerrUserId = 7, profileRestricted = false))
        )
        assertEquals(
            SeerrKeyMode.ADMIN,
            seerrKeyMode(SeerrCallIdentity("0", hasApiKey = true, seerrUserId = 7, profileRestricted = false))
        )
        assertEquals(
            SeerrKeyMode.NONE,
            seerrKeyMode(SeerrCallIdentity("0", hasApiKey = false, seerrUserId = 7, profileRestricted = false))
        )
    }

    @Test
    fun `customize home keeps the order of rows the dialog did not show`() {
        val saved = listOf("continue_watching", "trending", "top10", "genre_action", "my_list")
        // Opened from Movies: only trending and genre_action were listed, and the user swapped them.
        assertEquals(
            listOf("continue_watching", "genre_action", "top10", "trending", "my_list"),
            mergeRowOrder(saved, listOf("genre_action", "trending"))
        )
        // A row the saved order never had stays where the user put it.
        assertEquals(
            listOf("continue_watching", "trending", "next_up", "top10", "genre_action", "my_list"),
            mergeRowOrder(saved, listOf("trending", "next_up"))
        )
        assertEquals(
            listOf("continue_watching", "new_lib", "trending", "top10", "genre_action", "my_list"),
            mergeRowOrder(saved, listOf("new_lib", "trending"))
        )
        assertEquals(listOf("a", "b"), mergeRowOrder(emptyList(), listOf("a", "b", "a")))
    }

    @Test
    fun `unknown and provider-style ratings fail closed`() {
        assertEquals(ContentRatingHelper.UNRATED_RANK, ContentRatingHelper.ratingRank("Approved"))
        assertEquals(ContentRatingHelper.UNRATED_RANK, ContentRatingHelper.ratingRank("Not Rated"))
        assertEquals(4, ContentRatingHelper.ratingRank("Rated R"))
        assertEquals(4, ContentRatingHelper.ratingRank("US:R"))
        assertEquals(2, ContentRatingHelper.ratingRank("Rated PG"))
        assertEquals(3, ContentRatingHelper.ratingRank("PG-13"))
        assertEquals(1, ContentRatingHelper.ratingRank("TV-Y7"))
    }

    @Test
    fun `request dialog defaults to the Seerr admin's profile and root folder`() {
        val server = ArrServerOption(
            id = 1,
            name = "Radarr",
            is4k = false,
            isDefault = true,
            profiles = listOf(ArrQualityProfile(1, "Any"), ArrQualityProfile(4, "HD-1080p")),
            rootFolders = listOf("/movies", "/movies-kids"),
            defaultProfileId = 4,
            defaultRootFolder = "/movies-kids"
        )
        assertEquals(4, server.initialProfileId)
        assertEquals("/movies-kids", server.initialRootFolder)
        val stale = server.copy(defaultProfileId = 99, defaultRootFolder = "/gone")
        assertEquals(1, stale.initialProfileId)
        assertEquals("/movies", stale.initialRootFolder)
    }

    @Test
    fun `writes only fail over to the next address when they never reached a server`() {
        assertTrue(isSafeToRetryElsewhere("GET", java.net.SocketTimeoutException("timeout")))
        assertTrue(isSafeToRetryElsewhere("POST", java.net.ConnectException("refused")))
        assertTrue(isSafeToRetryElsewhere("POST", java.net.UnknownHostException("lan")))
        assertTrue(isSafeToRetryElsewhere("POST", java.net.SocketTimeoutException("connect timed out")))
        assertFalse(isSafeToRetryElsewhere("POST", java.net.SocketTimeoutException("timeout")))
        assertFalse(isSafeToRetryElsewhere("DELETE", java.io.IOException("unexpected end of stream")))
    }
}
