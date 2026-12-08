package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Mine
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassicHomeLogicTest {
    private fun mine(status: String) = Mine(1, "k1", "名1", "n1", "", "", "TV", 28, status, 11, 0.0, 90, emptyList(), 2020)

    @Test fun theStripHasThePreviousTheCurrentAndTheNextThree() {
        val chips = episodeStrip(7, "20 min left", null)
        assertEquals(listOf("Ep 6 · watched", "Ep 7 · 20 min left", "Ep 8", "Ep 9", "Ep 10"), chips.map { it.text })
        assertEquals(listOf(false, true, false, false, false), chips.map { it.current })
    }

    @Test fun theStripStopsAtTheLastEpisodeAndHasNoPreviousForTheFirst() {
        assertEquals(listOf("Ep 1 · Next episode", "Ep 2", "Ep 3"), episodeStrip(1, "Next episode", 3).map { it.text })
        assertEquals(emptyList<StripChip>(), episodeStrip(null, "x", 12))
    }

    @Test fun theAniListCardsSayTheirStatus() {
        val m = mine("CURRENT")
        assertEquals("Watching", m.statusName())
        assertEquals("Planning", m.copy(status = "PLANNING").statusName())
        assertEquals(listOf("On AniList: Watching", "Ep 11/28", "AniList 90"), ListTarget(m).chips())
        assertEquals(listOf("AniList 90"), ListTarget(m.copy(status = "PLANNING")).chips())
    }
}
