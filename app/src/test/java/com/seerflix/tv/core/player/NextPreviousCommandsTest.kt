package com.seerflix.tv.core.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextPreviousCommandsTest {

    private class Recorder : Player.Listener {
        var commands: Player.Commands? = null
        var playing: Boolean? = null
        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            commands = availableCommands
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
        }
    }

    @Test
    fun `command changes gain next and previous`() {
        val recorder = Recorder()
        val base = Player.Commands.Builder().add(Player.COMMAND_PLAY_PAUSE).build()
        NextPreviousCommandsListener(recorder).onAvailableCommandsChanged(base)
        val out = recorder.commands!!
        assertTrue(out.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(out.contains(Player.COMMAND_SEEK_TO_NEXT))
        assertTrue(out.contains(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(out.contains(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
        assertTrue(out.contains(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
    }

    @Test
    fun `other events still reach the wrapped listener`() {
        val recorder = Recorder()
        NextPreviousCommandsListener(recorder).onIsPlayingChanged(true)
        assertEquals(true, recorder.playing)
    }

    @Test
    fun `every Player Listener method is forwarded`() {
        val declared = NextPreviousCommandsListener::class.java.declaredMethods
            .map { it.name to it.parameterTypes.toList() }
            .toSet()
        val missing = Player.Listener::class.java.methods
            .filter { it.isDefault }
            .map { it.name to it.parameterTypes.toList() }
            .filterNot { it in declared }
        assertTrue("Not forwarded: $missing", missing.isEmpty())
    }
}
