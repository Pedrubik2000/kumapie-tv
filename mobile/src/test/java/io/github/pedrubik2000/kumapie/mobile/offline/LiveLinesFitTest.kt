package io.github.pedrubik2000.kumapie.mobile.offline

import io.github.pedrubik2000.kumapie.player.LineFit
import io.github.pedrubik2000.kumapie.player.LiveLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveLinesFitTest {
    private val jimaku = listOf(12.0, 15.5, 19.2, 24.0, 31.7, 33.1, 40.8, 47.3, 52.0, 58.6, 63.0, 70.4)

    @Test fun aShiftedReleaseIsFoundDespiteExtraAndMissingLines() {
        val english = jimaku.filterIndexed { i, _ -> i % 4 != 3 }.map { it + 2.4 + (if (it > 40) 0.05 else -0.05) } + listOf(5.0, 27.9, 44.4, 66.6)
        assertEquals(2.4, LineFit.fit(english.sorted(), jimaku)!!, 0.11)
    }

    @Test fun nothingWhenTheTracksDontAgree() =
        assertNull(LineFit.fit(listOf(3.3, 9.9, 17.1, 22.6, 28.0, 36.4, 41.9, 55.5), listOf(100.0, 230.0, 400.0)))

    @Test fun anEnglishFileIsPlacedPerPartOfTheEpisode() {
        val japanese = (0 until 120).runningFold(3.0) { t, i -> t + 2 + ((i * 7919) % 37) * 0.31 }
        val english = japanese.filterIndexed { i, _ -> i % 5 != 2 }.map { if (it < 300) it + 0.8 else it + 2.8 } + listOf(200.5, 450.2)
        val placed = LineFit.place(japanese, english.sorted())!!
        val onJapanese = placed.count { p -> japanese.any { kotlin.math.abs(it - p) <= 0.15 } }
        org.junit.Assert.assertTrue("$onJapanese of ${english.size}", onJapanese >= english.size - 2)
    }

    @Test fun signsTracksAreNotDialogue() {
        for (l in listOf("English Signs/Song [commie]", "Signs & Songs", "Forced", "English (OP/ED)")) org.junit.Assert.assertTrue(l, LiveLines.notDialogue(l))
        for (l in listOf("English Subs [commie]", "Full Subtitles", "Closed Captions", "日本語", "")) org.junit.Assert.assertFalse(l, LiveLines.notDialogue(l))
    }

    @Test fun chancePairsFitNothing() {
        val english = listOf(247.62, 249.02, 251.13, 256.07, 256.96, 257.85, 259.12, 262.86)
        val japanese = listOf(241.14, 243.73, 245.83, 250.78, 252.23, 260.21, 262.25, 270.4, 275.9, 281.3, 222.1, 230.6, 236.2)
        assertNull(LineFit.fit(english, japanese))
    }

    @Test fun aFileWithoutTheOpeningFitsOver60Seconds() {
        val japanese = (0 until 60).runningFold(6.0) { t, i -> t + 2 + ((i * 7919) % 37) * 0.31 }
        val english = japanese.filterIndexed { i, _ -> i % 4 != 1 }.map { it + 80.1 }.filter { it in 200.0..420.0 }
        assertEquals(80.1, LineFit.fit(english, japanese)!!, 0.11)
    }

    @Test fun aLooseTvFileFitsWhenFarAboveChance() {
        val r = kotlin.random.Random(7)
        val japanese = (0 until 380).runningFold(30.0) { t, _ -> t + 1.5 + r.nextDouble() * 4 }
        val english = japanese.mapIndexed { i, t -> t - 29.1 + if (i % 3 == 0) (r.nextDouble() - 0.5) * 0.1 else (r.nextDouble() - 0.5) * 3 }
        assertEquals(-29.1, LineFit.fit(english.sorted(), japanese)!!, 0.11)
    }

    @Test fun anotherEpisodesFileIsNotPlaced() =
        assertNull(LineFit.place((0 until 120).map { 3.0 + it * 5.1 }, (0 until 100).map { 7.3 + it * it * 0.061 }))
}
