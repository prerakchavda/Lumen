package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class IptvBrowserTest {
    private val news = IptvPlayable(IptvSection.LIVE, 1, "News")
    private val sport = IptvPlayable(IptvSection.LIVE, 2, "Sport")

    @Test fun callbacksBelongToThePreparedStreamOnly() {
        val stream = IptvStream(news, "https://example.org", false, "test", 0L, token = 1)
        val playing = IptvPlayerState(queue = listOf(news), stream = stream)
        assertEquals(true, playing.acceptsCallback(1))
        assertEquals(false, playing.acceptsCallback(null))
        assertEquals(false, playing.acceptsCallback(2))
        assertEquals(false, playing.copy(queue = listOf(sport)).acceptsCallback(1))
        assertEquals(false, playing.copy(error = "failed").acceptsCallback(1))
        assertEquals(false, playing.copy(watchTimeBlockedMessage = "limit").acceptsCallback(1))
    }

    @Test fun unrelatedGroupDoesNotReplaceOrHighlightThePlayingStream() {
        val state = IptvPlayerState(queue = listOf(news), browsedChannels = listOf(sport))
        val browser = state.forChannelBrowser()
        assertNull(browser.current)
        assertEquals(-1, browser.index)
        assertEquals(sport, browser.queue.first())
        assertSame(news, state.current)
    }

    @Test fun highlightTracksTheChannelIdAcrossGroupReordering() {
        val state = IptvPlayerState(queue = listOf(news), browsedChannels = listOf(sport, news))
        assertEquals(1, state.forChannelBrowser().index)
        assertSame(news, state.forChannelBrowser().current)
    }

    @Test fun noGroupRequiresNoCopy() {
        val state = IptvPlayerState(queue = listOf(news))
        assertSame(state, state.forChannelBrowser())
    }
    private fun channel(id: Long, number: Int, group: String) =
        IptvChannel(id, number, "Channel $id", null, group, null, false, 0)

    @Test fun numberSelectionOnlyUsesVisibleChannels() {
        val groups = listOf(IptvCategory("a", "News"), IptvCategory("b", "Adult"), IptvCategory("c", "Music"))
        val visibility = ChannelVisibility(groups, setOf("LIVE:c"), true)
        val channels = listOf(channel(1, 1, "a"), channel(2, 2, "b"), channel(3, 3, "c"))
        assertEquals(listOf(groups.first()), visibility.groups)
        assertNull(channels.numberedQueue(2, visibility::allows))
        assertNull(channels.numberedQueue(3, visibility::allows))
        assertEquals(1, channels.numberedQueue(1, visibility::allows)!!.first.size)
    }

    @Test fun channelNumbersAreSortedWithoutDuplicateStreamIds() {
        val channels = listOf(channel(2, 20, "a"), channel(1, 10, "a"), channel(2, 20, "a"))
        val (items, index) = channels.numberedQueue(20) { true }!!
        assertEquals(listOf(1L, 2L), items.map { it.id })
        assertEquals(1, index)
    }
}
