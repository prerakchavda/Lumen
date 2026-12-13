package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.LiveTvReminder
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hidden channels, guide search, reminders and the Multiview grid. */
class LiveTvExtrasTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L

    private fun prog(id: String, title: String, startMin: Long, endMin: Long, episode: String? = null) =
        LiveTvProgram(id = id, title = title, startMs = now + startMin * min, endMs = now + endMin * min, episodeTitle = episode)

    private fun ch(id: String, name: String, number: String? = null, vararg programs: LiveTvProgram) =
        LiveTvChannel(id = id, number = number, name = name, logoUrl = null, programs = programs.toList())

    @Test
    fun `visibleChannels drops hidden ones but keeps the playing channel`() {
        val list = listOf(ch("a", "A"), ch("b", "B"), ch("c", "C"))
        assertEquals(listOf("a", "c"), LiveTvEpgHelper.visibleChannels(list, listOf("b")).map { it.id })
        assertEquals(listOf("a", "b", "c"), LiveTvEpgHelper.visibleChannels(list, listOf("b"), keepId = "b").map { it.id })
        assertEquals(list, LiveTvEpgHelper.visibleChannels(list, emptyList()))
    }

    @Test
    fun `surfing skips hidden channels`() {
        val list = listOf(ch("a", "A"), ch("b", "B"), ch("c", "C"))
        val visible = LiveTvEpgHelper.visibleChannels(list, listOf("b"), keepId = "a")
        assertEquals("c", LiveTvEpgHelper.nextChannelId(visible, "a", +1)?.id)
    }

    @Test
    fun `searchGuide lists channels, then on now, then upcoming by start time`() {
        val channels = listOf(
            ch("espn", "ESPN", "20",
                prog("p1", "College Football", -30, 90),
                prog("p2", "SportsCenter", 90, 150)),
            ch("fox", "FOX Sports", "21",
                prog("p3", "NFL Football: Lakers? no", 200, 380),
                prog("p4", "Football Night", 60, 120)),
            ch("news", "News 4", "4",
                prog("p0", "Old Football Replay", -120, -10))
        )
        val hits = LiveTvEpgHelper.searchGuide(channels, "football", now)
        // Ended programmes are left out; on now first, then by start time.
        assertEquals(listOf("p1", "p4", "p3"), hits.map { it.program?.id })

        val sports = LiveTvEpgHelper.searchGuide(channels, "sports", now)
        assertEquals(null, sports.first().program) // the channel "FOX Sports"
        assertEquals("fox", sports.first().channel.id)
        assertTrue(sports.any { it.program?.id == "p2" })
    }

    @Test
    fun `searchGuide ignores accents and case and matches episode titles and channel numbers`() {
        val channels = listOf(
            ch("k", "Kids", "7", prog("p1", "Pokémon Horizons", 0, 30)),
            ch("d", "Drama", "8", prog("p2", "Grey's Anatomy", 30, 90, episode = "The Pokemon Episode"))
        )
        assertEquals(listOf("p1", "p2"), LiveTvEpgHelper.searchGuide(channels, "POKEMON", now).map { it.program?.id })
        assertEquals("d", LiveTvEpgHelper.searchGuide(channels, "8", now).single().channel.id)
        assertTrue(LiveTvEpgHelper.searchGuide(channels, "p", now).isEmpty())
    }

    @Test
    fun `reminders are due a minute before the start and until the end`() {
        val r = LiveTvReminder(programId = "p", channelId = "c", title = "Game", startMs = now + 5 * min, endMs = now + 65 * min)
        assertTrue(LiveTvEpgHelper.dueReminders(listOf(r), now).isEmpty())
        assertEquals(listOf(r), LiveTvEpgHelper.dueReminders(listOf(r), now + 4 * min + 1))
        assertEquals(listOf(r), LiveTvEpgHelper.dueReminders(listOf(r), now + 30 * min))
        assertTrue(LiveTvEpgHelper.dueReminders(listOf(r), now + 65 * min).isEmpty())
    }

    @Test
    fun `withReminder replaces the same programme and drops finished ones`() {
        val old = LiveTvReminder("old", "c", "Old", startMs = now - 120 * min, endMs = now - 60 * min)
        val a = LiveTvReminder("a", "c", "A", startMs = now + 60 * min, endMs = now + 90 * min)
        val a2 = a.copy(title = "A (updated)")
        val b = LiveTvReminder("b", "c", "B", startMs = now + 10 * min)
        val list = UserProfile.withReminder(UserProfile.withReminder(listOf(old, a), b, now), a2, now)
        assertEquals(listOf("b", "a"), list.map { it.programId })
        assertEquals("A (updated)", list.last().title)
        // No end time: kept for an hour after the start.
        assertTrue(UserProfile.reminderStillUseful(b, now + 69 * min))
        assertFalse(UserProfile.reminderStillUseful(b, now + 71 * min))
    }

    @Test
    fun `canRemind only for programmes that have not started`() {
        assertTrue(LiveTvEpgHelper.canRemind(prog("p", "Later", 10, 40), now))
        assertFalse(LiveTvEpgHelper.canRemind(prog("p", "Now", -10, 40), now))
        assertFalse(LiveTvEpgHelper.canRemind(null, now))
    }

    @Test
    fun `multiview grid shapes`() {
        assertEquals(1 to 1, LiveTvEpgHelper.multiviewGrid(1))
        assertEquals(2 to 1, LiveTvEpgHelper.multiviewGrid(2))
        assertEquals(2 to 2, LiveTvEpgHelper.multiviewGrid(3))
        assertEquals(2 to 2, LiveTvEpgHelper.multiviewGrid(4))
    }

    @Test
    fun `multiview grid grows to 3x3 and capacity follows the decoders`() {
        assertEquals(3 to 2, LiveTvEpgHelper.multiviewGrid(5))
        assertEquals(3 to 2, LiveTvEpgHelper.multiviewGrid(6))
        assertEquals(3 to 3, LiveTvEpgHelper.multiviewGrid(7))
        assertEquals(3 to 3, LiveTvEpgHelper.multiviewGrid(9))
        assertEquals(4, LiveTvEpgHelper.multiviewCapacity(null))
        assertEquals(2, LiveTvEpgHelper.multiviewCapacity(2))
        assertEquals(7, LiveTvEpgHelper.multiviewCapacity(8))
        assertEquals(LiveTvEpgHelper.MULTIVIEW_MAX_TILES, LiveTvEpgHelper.multiviewCapacity(32))
    }
}
