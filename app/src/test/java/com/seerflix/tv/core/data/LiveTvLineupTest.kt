package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveChannelGroup
import com.seerflix.tv.core.model.LiveChannelSort
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvLayout
import com.seerflix.tv.core.model.LiveTvProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Channel sorting, custom groups, duplicate merging and the guide time offset. */
class LiveTvLineupTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L

    private fun ch(
        id: String,
        name: String,
        number: String? = null,
        favorite: Boolean = false,
        programs: List<LiveTvProgram> = emptyList()
    ) = LiveTvChannel(id = id, number = number, name = name, logoUrl = null, programs = programs, isFavorite = favorite)

    private val lineup = listOf(
        ch("a", "Zebra TV", "3"),
        ch("b", "alpha", "10"),
        ch("c", "Mango", "2")
    )

    @Test
    fun `sort by number, name, provider and custom order`() {
        assertEquals(listOf("c", "a", "b"), LiveTvLineup.sort(lineup, LiveTvLayout(sort = LiveChannelSort.NUMBER)).map { it.id })
        assertEquals(listOf("b", "c", "a"), LiveTvLineup.sort(lineup, LiveTvLayout(sort = LiveChannelSort.NAME)).map { it.id })
        assertEquals(listOf("a", "b", "c"), LiveTvLineup.sort(lineup, LiveTvLayout(sort = LiveChannelSort.PROVIDER)).map { it.id })
        val custom = LiveTvLayout(sort = LiveChannelSort.CUSTOM, customOrder = listOf("b", "a"))
        // Channels missing from the saved order keep their place after the ordered ones.
        assertEquals(listOf("b", "a", "c"), LiveTvLineup.sort(lineup, custom).map { it.id })
    }

    @Test
    fun `move clamps at the ends`() {
        assertEquals(listOf("b", "a", "c"), LiveTvLineup.move(listOf("a", "b", "c"), "a", 1))
        assertEquals(listOf("a", "b", "c"), LiveTvLineup.move(listOf("a", "b", "c"), "a", -1))
        assertEquals(listOf("b", "c", "a"), LiveTvLineup.move(listOf("a", "b", "c"), "a", 99))
    }

    @Test
    fun `moveChannel in the whole lineup switches to my order`() {
        val layout = LiveTvLineup.moveChannel(LiveTvLayout(), lineup, lineup, "c", -1, null)
        assertEquals(LiveChannelSort.CUSTOM, layout.sort)
        assertEquals(listOf("a", "c", "b"), layout.customOrder)
    }

    @Test
    fun `moveChannel inside a custom group reorders only that group`() {
        val group = LiveChannelGroup(id = "g1", name = "Sport", channelIds = listOf("a", "c"))
        val layout = LiveTvLayout(customGroups = listOf(group))
        val key = LiveTvLineup.customKey("g1")
        val moved = LiveTvLineup.moveChannel(layout, lineup, lineup, "c", -1, key)
        assertEquals(listOf("c", "a"), moved.customGroups.single().channelIds)
        assertEquals(LiveChannelSort.PROVIDER, moved.sort)
        assertEquals(listOf("c", "a"), LiveTvLineup.channelsIn(key, lineup, moved).map { it.id })
    }

    @Test
    fun `custom groups toggle, rename, hide and delete`() {
        var layout = LiveTvLayout(customGroups = listOf(LiveChannelGroup("g1", "Mine", emptyList())))
        layout = LiveTvLineup.toggleInGroup(layout, "g1", "b")
        assertEquals(listOf("b"), layout.customGroups.single().channelIds)
        layout = LiveTvLineup.toggleInGroup(layout, "g1", "b")
        assertTrue(layout.customGroups.single().channelIds.isEmpty())
        val key = LiveTvLineup.customKey("g1")
        layout = LiveTvLineup.renameGroup(layout, key, "Favourites 2")
        assertEquals("Favourites 2", layout.customGroups.single().name)
        layout = LiveTvLineup.toggleGroupHidden(layout, key)
        assertTrue(key in layout.hiddenGroups)
        layout = LiveTvLineup.deleteGroup(layout, key)
        assertTrue(layout.customGroups.isEmpty())
    }

    @Test
    fun `duplicateKey ignores quality tags and punctuation but keeps +1`() {
        assertEquals(LiveTvLineup.duplicateKey("ESPN"), LiveTvLineup.duplicateKey("ESPN HD"))
        assertEquals(LiveTvLineup.duplicateKey("ESPN"), LiveTvLineup.duplicateKey("espn (FHD)"))
        assertEquals(LiveTvLineup.duplicateKey("Télé Matin"), LiveTvLineup.duplicateKey("TELE MATIN 4K"))
        assertNotEquals(LiveTvLineup.duplicateKey("ITV"), LiveTvLineup.duplicateKey("ITV +1"))
        assertNotEquals(LiveTvLineup.duplicateKey("ESPN"), LiveTvLineup.duplicateKey("ESPN 2"))
    }

    @Test
    fun `mergeDuplicates keeps the copy with the guide and remembers the others`() {
        val guide = listOf(LiveTvProgram("p1", "News", startMs = now, endMs = now + 30 * min))
        val channels = listOf(
            ch("1", "ESPN", "5"),
            ch("2", "BBC One", "1"),
            ch("3", "ESPN HD", "50", programs = guide)
        )
        val merged = LiveTvLineup.mergeDuplicates(channels)
        assertEquals(2, merged.size)
        val espn = merged.first()
        assertEquals("3", espn.id)
        assertEquals(listOf("1"), espn.alternateIds)
        assertEquals(listOf("3", "1"), espn.allIds)
        assertEquals(espn, LiveTvLineup.find(merged, "1"))
    }

    @Test
    fun `mergeDuplicates prefers a favourite copy`() {
        val merged = LiveTvLineup.mergeDuplicates(listOf(ch("1", "ESPN"), ch("2", "ESPN HD", favorite = true)))
        assertEquals("2", merged.single().id)
        assertTrue(merged.single().isFavorite)
    }

    @Test
    fun `guide offset shifts programmes and recomputes what is on now`() {
        val programs = listOf(
            LiveTvProgram("p1", "Early", startMs = now - 60 * min, endMs = now),
            LiveTvProgram("p2", "Late", startMs = now, endMs = now + 60 * min)
        )
        val shifted = LiveTvLineup.withEpgOffset(ch("1", "One", programs = programs), 30, now)
        assertEquals(30, shifted.epgOffsetMinutes)
        assertEquals(now - 30 * min, shifted.programs[0].startMs)
        assertEquals("p1", shifted.currentProgram?.id)
        val offsets = LiveTvLineup.withOffset(emptyMap(), "1", 15)
        assertEquals(mapOf("1" to 15), offsets)
        assertTrue(LiveTvLineup.withOffset(offsets, "1", 0).isEmpty())
    }

    @Test
    fun `arrange applies offset, merge and sort together`() {
        val layout = LiveTvLayout(sort = LiveChannelSort.NAME, mergeDuplicates = true, epgOffsetMinutes = mapOf("b" to 60))
        val arranged = LiveTvLineup.arrange(lineup + ch("d", "Zebra TV HD"), layout, now)
        assertEquals(listOf("b", "c", "a"), arranged.map { it.id })
        assertEquals(60, arranged.first().epgOffsetMinutes)
        assertEquals(listOf("d"), arranged.last().alternateIds)
    }
}
