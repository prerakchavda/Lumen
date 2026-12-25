package com.seerflix.tv.core.tv

import android.net.Uri
import androidx.tvprovider.media.tv.TvContractCompat.PreviewPrograms
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What Lumen writes to the TV launcher: its own channel and the shared Watch Next row. */
class TvChannelSyncManagerTest {

    @get:Rule
    val androidSdk = AndroidSdkRule()

    private val launcher = FakeLauncherProvider()
    private val manager = TvChannelSyncManager(launcher)

    private val movie = UnifiedMediaItem(
        id = "jf_m1",
        tmdbId = 603,
        jellyfinId = "m1",
        mediaType = MediaType.MOVIE,
        title = "The Matrix",
        posterUrl = "http://jf/Items/m1/Images/Primary?maxWidth=400",
        backdropUrl = "http://jf/Items/m1/Images/Backdrop/0"
    )

    @Test
    fun `an empty catalog clears what another profile left on the channel`() = runBlocking {
        sync(listOf(movie))
        assertEquals(1, launcher.previews.size)

        sync(emptyList())
        assertTrue(launcher.previews.isEmpty())

        // The same titles are written again afterwards, not taken for unchanged.
        sync(listOf(movie))
        assertEquals(listOf("The Matrix"), launcher.previews.map { it.values.getAsString("title") })
    }

    @Test
    fun `an empty catalog does not create a channel`() = runBlocking {
        sync(emptyList())
        assertTrue(launcher.channels.isEmpty())
    }

    @Test
    fun `the channel is created once and given a logo once`() = runBlocking {
        sync(listOf(movie))
        sync(listOf(movie.copy(id = "jf_m2", jellyfinId = "m2")))

        val channel = launcher.channels.single()
        assertEquals("Lumen", channel.values.getAsString("display_name"))
        assertEquals(listOf(channel.id), launcher.browsableRequests)
        assertEquals(listOf(channel.id), launcher.logosStoredFor)

        // A channel made by an earlier version, seen by a new process, gets its logo too.
        TvChannelSyncManager(launcher).sync(listOf(movie))
        assertEquals(channel, launcher.channels.single())
        assertEquals(listOf(channel.id, channel.id), launcher.logosStoredFor)
    }

    @Test
    fun `Watch Next art is declared with the shape it has`() {
        val landscape = PreviewPrograms.ASPECT_RATIO_16_9
        val portrait = PreviewPrograms.ASPECT_RATIO_2_3

        assertEquals(landscape, watchNextRatio(movie))
        assertEquals(portrait, watchNextRatio(movie.copy(backdropUrl = null)))
        // Without a backdrop the catalog offers a larger copy of the poster in its place.
        assertEquals(
            portrait,
            watchNextRatio(movie.copy(backdropUrl = "http://jf/Items/m1/Images/Primary?maxWidth=1280"))
        )
        assertEquals(portrait, previewRatio(movie))
        assertEquals(landscape, previewRatio(movie.copy(posterUrl = null)))
    }

    @Test
    fun `ids survive the trip through a deep link`() {
        val id = "s00aa11/m 1?x#y"

        val player = TvChannelSyncManager.buildPlayerDeepLink(id)
        assertEquals("player", player.host)
        assertEquals(listOf(id), player.pathSegments)

        val details = TvChannelSyncManager.buildDetailsDeepLink(movie.copy(jellyfinId = id))
        assertEquals(listOf("603", id, "MOVIE"), details.pathSegments)
        assertEquals(
            Uri.parse("seerflix://details/603/none/MOVIE"),
            TvChannelSyncManager.buildDetailsDeepLink(movie.copy(jellyfinId = null))
        )
    }

    @Test
    fun `bogus runtimes and positions stay within what the launcher accepts`() {
        assertEquals(60_000 to 30_000, watchNextTimes(runtimeTicks = 600_000_000L, resumeTicks = 300_000_000L))
        assertEquals(Int.MAX_VALUE to Int.MAX_VALUE, watchNextTimes(Long.MAX_VALUE, Long.MAX_VALUE))
        assertEquals("past the end", 60_000 to 60_000, watchNextTimes(600_000_000L, 900_000_000L))
        assertEquals("before the start", 60_000 to 0, watchNextTimes(600_000_000L, -5L * 10_000L))
    }

    @Test
    fun `Watch Next rows are updated in place and dropped once finished`() = runBlocking {
        manager.syncWatchNextOnly(listOf(movie), profileLocked = false)
        val first = launcher.watchNext.single()

        manager.syncWatchNextOnly(listOf(movie.copy(title = "Matrix")), profileLocked = false)
        assertEquals(first.id, launcher.watchNext.single().id)
        assertNotEquals(first.values, launcher.watchNext.single().values)

        manager.syncWatchNextOnly(emptyList(), profileLocked = false)
        assertTrue(launcher.watchNext.isEmpty())
    }

    private suspend fun sync(items: List<UnifiedMediaItem>) = manager.sync(items)

    private suspend fun TvChannelSyncManager.sync(items: List<UnifiedMediaItem>) =
        syncHomeChannels(continueWatching = emptyList(), featuredRows = items)

    private fun watchNextRatio(item: UnifiedMediaItem): Int? =
        TvChannelSyncManager.buildWatchNextProgram(item)!!.toContentValues()
            .getAsInteger(PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO)

    private fun previewRatio(item: UnifiedMediaItem): Int? =
        TvChannelSyncManager.buildPreviewProgram(1L, item, 1).toContentValues()
            .getAsInteger(PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO)

    private fun watchNextTimes(runtimeTicks: Long, resumeTicks: Long): Pair<Int, Int> {
        val item = movie.copy(runtimeTicks = runtimeTicks, resumePositionTicks = resumeTicks)
        val values = TvChannelSyncManager.buildWatchNextProgram(item)!!.toContentValues()
        return values.getAsInteger(PreviewPrograms.COLUMN_DURATION_MILLIS) to
            values.getAsInteger(PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS)
    }
}
