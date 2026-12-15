package com.seerflix.tv.core.data

import com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection
import com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvFilter
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LiveTvGuide2Test {

    private val hour = 3_600_000L

    private fun channel(
        id: String,
        number: String?,
        current: LiveTvProgram? = null,
        fav: Boolean = false,
        groups: List<String> = emptyList()
    ) =
        LiveTvChannel(
            id = id,
            number = number,
            name = "Ch $id",
            logoUrl = null,
            currentProgram = current,
            programs = listOfNotNull(current),
            isFavorite = fav,
            groups = groups
        )

    private fun program(
        id: String,
        sports: Boolean = false,
        movie: Boolean = false,
        news: Boolean = false,
        kids: Boolean = false
    ) =
        LiveTvProgram(
            id = id,
            title = id,
            startMs = 0L,
            endMs = 2 * hour,
            isSports = sports,
            isMovie = movie,
            isNews = news,
            isKids = kids
        )

    private val lineup = listOf(
        channel("a", "2"),
        channel("b", "007"),
        channel("c", "201"),
        channel("d", "205"),
        channel("e", "5.1")
    )

    @Test
    fun `typed channel numbers match exactly, ignoring leading zeros`() {
        assertEquals("b", LiveTvEpgHelper.channelForNumber(lineup, "7")?.id)
        assertEquals("b", LiveTvEpgHelper.channelForNumber(lineup, "007")?.id)
        assertEquals("a", LiveTvEpgHelper.channelForNumber(lineup, "2")?.id)
        assertEquals("e", LiveTvEpgHelper.channelForNumber(lineup, "5.1")?.id)
        assertNull(LiveTvEpgHelper.channelForNumber(lineup, "20"))
        assertNull(LiveTvEpgHelper.channelForNumber(lineup, ""))
    }

    @Test
    fun `while typing, a prefix previews the first channel it can become`() {
        assertEquals("c", LiveTvEpgHelper.channelForNumber(lineup, "20", allowPrefix = true)?.id)
        // An exact match still wins over a longer number that starts the same.
        assertEquals("a", LiveTvEpgHelper.channelForNumber(lineup, "2", allowPrefix = true)?.id)
        assertNull(LiveTvEpgHelper.channelForNumber(lineup, "9", allowPrefix = true))
    }

    @Test
    fun `category follows the programme flags with sports first`() {
        assertEquals(ProgramCategory.SPORTS, LiveTvEpgHelper.categoryOf(program("x", sports = true, news = true)))
        assertEquals(ProgramCategory.MOVIE, LiveTvEpgHelper.categoryOf(program("x", movie = true)))
        assertEquals(ProgramCategory.NEWS, LiveTvEpgHelper.categoryOf(program("x", news = true)))
        assertEquals(ProgramCategory.KIDS, LiveTvEpgHelper.categoryOf(program("x", kids = true, movie = true)))
        assertEquals(ProgramCategory.OTHER, LiveTvEpgHelper.categoryOf(program("x")))
        assertEquals(ProgramCategory.OTHER, LiveTvEpgHelper.categoryOf(null))
    }

    @Test
    fun `now line sits inside the window only`() {
        val start = 10 * hour
        assertEquals(0f, LiveTvEpgHelper.nowLineFraction(start, start)!!, 0.0001f)
        assertEquals(0.5f, LiveTvEpgHelper.nowLineFraction(start, start + 90 * 60_000L)!!, 0.0001f)
        assertNull(LiveTvEpgHelper.nowLineFraction(start, start - 1))
        assertNull(LiveTvEpgHelper.nowLineFraction(start, start + LiveTvEpgHelper.GRID_WINDOW_MS))
    }

    @Test
    fun `jump targets land on half-hour slots inside the loaded guide`() {
        val base = 10 * hour
        assertEquals(0, LiveTvEpgHelper.slotOffsetFor(base, base))
        assertEquals(4, LiveTvEpgHelper.slotOffsetFor(base, base + 2 * hour + 10 * 60_000L))
        assertEquals(0, LiveTvEpgHelper.slotOffsetFor(base, base - hour))
        assertEquals(LiveTvEpgHelper.MAX_WINDOW_OFFSET_SLOTS, LiveTvEpgHelper.slotOffsetFor(base, base + 100 * hour))
    }

    @Test
    fun `prime time is tonight while it is ahead, else tomorrow`() {
        val zone = ZoneId.of("America/New_York")
        val afternoon = ZonedDateTime.of(2026, 12, 13, 15, 10, 0, 0, zone).toInstant().toEpochMilli()
        val late = ZonedDateTime.of(2026, 12, 13, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            ZonedDateTime.of(2026, 12, 13, 20, 0, 0, 0, zone).toInstant().toEpochMilli(),
            LiveTvEpgHelper.nextLocalHour(afternoon, 20, zone)
        )
        assertEquals(
            ZonedDateTime.of(2026, 12, 14, 20, 0, 0, 0, zone).toInstant().toEpochMilli(),
            LiveTvEpgHelper.nextLocalHour(late, 20, zone)
        )
        assertEquals(
            ZonedDateTime.of(2026, 12, 14, 8, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli(),
            LiveTvEpgHelper.tomorrowAt(
                ZonedDateTime.of(2026, 12, 13, 23, 59, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli(),
                8,
                ZoneOffset.UTC
            )
        )
    }

    @Test
    fun `recent channels keep watch order and skip channels that left the lineup`() {
        assertEquals(listOf("c", "a"), LiveTvEpgHelper.recentChannels(lineup, listOf("c", "gone", "a")).map { it.id })
        assertTrue(LiveTvEpgHelper.recentChannels(lineup, emptyList()).isEmpty())
        assertTrue(LiveTvFilter.RECENT.matches(lineup[0], listOf("a")))
        assertTrue(!LiveTvFilter.RECENT.matches(lineup[1], listOf("a")))
    }

    @Test
    fun `profile keeps a short most-recent-first channel history`() {
        var ids = emptyList<String>()
        (1..20).forEach { ids = UserProfile.withRecentChannel(ids, "ch$it") }
        assertEquals(UserProfile.MAX_RECENT_CHANNELS, ids.size)
        assertEquals("ch20", ids.first())
        ids = UserProfile.withRecentChannel(ids, "ch15")
        assertEquals("ch15", ids.first())
        assertEquals(1, ids.count { it == "ch15" })
        assertEquals(ids, UserProfile.withRecentChannel(ids, ""))
    }

    @Test
    fun `provider groups only become filters when there are at least two`() {
        assertTrue(LiveTvEpgHelper.channelGroups(listOf(channel("a", "1", groups = listOf("Sports")))).isEmpty())
        assertEquals(
            listOf("News", "Sports", "Kids"),
            LiveTvEpgHelper.channelGroups(
                listOf(
                    channel("a", "1", groups = listOf("News")),
                    channel("b", "2", groups = listOf("Sports", "News")),
                    channel("c", "3", groups = listOf("Kids"))
                )
            )
        )
    }

    @Test
    fun `on now hub groups what is airing by category and drops empty rows`() {
        val channels = listOf(
            channel("espn", "206", program("game", sports = true), fav = true),
            channel("hbo", "501", program("film", movie = true)),
            channel("cnn", "202", program("report", news = true)),
            channel("misc", "300", program("show"))
        )
        val sections = LiveTvEpgHelper.onNowSections(channels, nowMs = hour, recentIds = listOf("cnn"))
        assertEquals(
            listOf(
                OnNowSection.RECENT,
                OnNowSection.FAVORITES,
                OnNowSection.SPORTS,
                OnNowSection.MOVIES,
                OnNowSection.NEWS,
                OnNowSection.ALL
            ),
            sections.map { it.first }
        )
        assertEquals(listOf("cnn"), sections.first { it.first == OnNowSection.RECENT }.second.map { it.id })
        assertEquals(listOf("espn"), sections.first { it.first == OnNowSection.SPORTS }.second.map { it.id })
        assertEquals(4, sections.first { it.first == OnNowSection.ALL }.second.size)
    }

    @Test
    fun `season and episode label`() {
        assertEquals("S2 E5", LiveTvProgram("p", "T", seasonNumber = 2, episodeNumber = 5).seasonEpisodeLabel)
        assertEquals("E12", LiveTvProgram("p", "T", episodeNumber = 12).seasonEpisodeLabel)
        assertNull(LiveTvProgram("p", "T", seasonNumber = 2).seasonEpisodeLabel)
    }
}
