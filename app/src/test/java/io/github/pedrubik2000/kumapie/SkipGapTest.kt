package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.player.songGap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dandadan 2 on the bedroom TV (2026-12-05): → in a 45 s+ fight without talking skipped it as an "intro". */
class SkipGapTest {
    private fun scene(start: Double, end: Double, text: String = "台詞") =
        Scene("$start", 0, start, end, true, 0, false, listOf(Cue(start, end, listOf(Segment(text, null)))), emptyList(), emptyMap())

    private val episode = listOf(scene(10.0, 12.0), scene(600.0, 602.0), scene(660.0, 662.0), scene(1300.0, 1302.0))

    @Test fun aQuietFightMidEpisodeIsNoIntro() = assertFalse(songGap(episode, from = 602.0, to = 660.0, pos = 620.0))

    @Test fun aGapInTheFirstMinutesIsTheOpening() = assertTrue(songGap(episode, from = 12.0, to = 600.0, pos = 100.0))

    @Test fun afterTheLastLineIsTheEnding() = assertTrue(songGap(episode, from = 1302.0, to = 1440.0, pos = 1350.0))

    @Test fun sungLinesMidEpisodeAreASong() =
        assertTrue(songGap(episode + scene(630.0, 640.0, "♪ うた"), from = 602.0, to = 660.0, pos = 620.0))
}
