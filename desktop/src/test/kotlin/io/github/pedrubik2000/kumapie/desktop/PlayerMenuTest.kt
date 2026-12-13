package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Subtitles
import io.github.pedrubik2000.kumapie.player.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerMenuTest {
    @Test
    fun modesCycleJapaneseBothHidden() {
        assertEquals(Subtitles.BOTH, nextMode(Subtitles.TARGET))
        assertEquals(Subtitles.HIDDEN, nextMode(Subtitles.BOTH))
        assertEquals(Subtitles.TARGET, nextMode(Subtitles.HIDDEN))
        assertEquals(Subtitles.TARGET, nextMode(Subtitles.BLURRED))
    }

    @Test
    fun skipOnlyTheSongPlayingOrJustAhead() {
        val songs = listOf(Song(42.0, 132.0, false), Song(1300.0, 1390.0, true))
        assertNull(nextSong(songs, 10.0))
        assertEquals(songs[0], nextSong(songs, 35.0))
        assertEquals(songs[0], nextSong(songs, 100.0))
        assertNull(nextSong(songs, 200.0))
        assertEquals(songs[1], nextSong(songs, 1295.0))
        assertNull(nextSong(songs, 1395.0))
    }
}
