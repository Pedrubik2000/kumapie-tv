package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.player.Song
import io.github.pedrubik2000.kumapie.player.lineAfter
import io.github.pedrubik2000.kumapie.player.lineBefore
import io.github.pedrubik2000.kumapie.player.lyricSongs
import io.github.pedrubik2000.kumapie.player.songAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongsTest {
    private fun scene(start: Double, end: Double, text: String = "台詞") =
        Scene("$start", 0, start, end, true, 0, false, listOf(Cue(start, end, listOf(Segment(text, null)))), emptyList(), emptyMap())

    private val talk = listOf(scene(10.0, 12.0), scene(200.0, 202.0), scene(600.0, 602.0), scene(1300.0, 1302.0))

    @Test fun aLongSilenceIsNoSong() = assertEquals(emptyList<Song>(), lyricSongs(talk))

    @Test fun lyricLinesMakeTheOpeningAndTheEnding() {
        val sung = (0 until 9).map { scene(60.0 + it * 10, 68.0 + it * 10, "♪ うた") } + (0 until 9).map { scene(1310.0 + it * 10, 1318.0 + it * 10, "♪ うた") }
        assertEquals(listOf(Song(60.0, 148.0, ending = false), Song(1310.0, 1398.0, ending = true)), lyricSongs((talk + sung).sortedBy { it.start }))
    }

    @Test fun oneSungLineIsNoSong() = assertEquals(emptyList<Song>(), lyricSongs(talk + scene(630.0, 640.0, "♪ うた")))

    @Test fun songAtStopsOneSecondBeforeItsEnd() {
        val s = listOf(Song(60.0, 150.0, false))
        assertEquals(s[0], songAt(s, 60.0))
        assertNull(songAt(s, 149.5))
        assertNull(songAt(s, 59.0))
    }

    private val starts = listOf(10.0, 15.0, 15.0, 100.0)

    @Test fun rightJumpsToANearLine() = assertEquals(1, lineAfter(starts, 11.0, 10.0))

    @Test fun rightGivesNoLineWhenTheNextIsFar() = assertNull(lineAfter(starts, 16.0, 10.0))

    @Test fun rightTakesALineAboutToStart() = assertEquals(3, lineAfter(starts, 99.9, 10.0))

    @Test fun leftGoesToTheLineBeforeTheOneShownEvenAtItsEnd() = assertEquals(0, lineBefore(starts, 1, 17.0, 10.0))

    @Test fun leftPassesLinesThatShareAStart() = assertEquals(1, lineBefore(starts, 2, 16.0, 10.0))

    @Test fun leftGivesNoLineWhenTheOneBeforeIsFar() = assertNull(lineBefore(starts, 3, 101.0, 10.0))

    @Test fun leftBeforeTheFirstLineGivesNoLine() = assertNull(lineBefore(starts, -1, 3.0, 10.0))
}
