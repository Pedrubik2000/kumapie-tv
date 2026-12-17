package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.Headword
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AltStopsTest {
    private fun words(vararg w: String) = w.map { Headword(it, "かける", emptyList()) }

    @Test fun noAlternativesNoStops() = assertEquals(0, altStops(Alts(emptyList(), emptyList(), emptyList()), emptySet(), true).size)

    @Test fun fourOrMoreInAGroupFoldToTwoAndAMoreRow() {
        val stops = altStops(Alts(emptyList(), emptyList(), words("書ける", "欠ける", "駆ける", "賭ける", "架ける")), emptySet(), false)
        assertEquals(listOf("書ける", "欠ける", null), stops.map { it.hw?.expression })
        assertEquals(listOf("駆ける", "賭ける", "架ける"), stops[2].hidden.map { it.expression })
        assertEquals(5, altStops(Alts(emptyList(), emptyList(), words("書ける", "欠ける", "駆ける", "賭ける", "架ける")), setOf(2), false).size)
    }

    @Test fun theMeaningsLineIsTheFirstStopWhenThereAreMoreMeanings() {
        val stops = altStops(Alts(words("今日"), emptyList(), emptyList()), emptySet(), true)
        assertEquals(MEANINGS, stops.first().group)
        assertNull(stops.first().hw)
        assertEquals(2, stops.size)
    }

    @Test fun okUsesTheWordThenFoldsAndUnfoldsAndListsAll() {
        val ui = TvCardState()
        ui.alts = Alts(emptyList(), emptyList(), words("書ける", "欠ける", "駆ける", "賭ける"))
        ui.focus = 0
        ui.activate()
        assertEquals("書ける", ui.used?.expression)
        assertNull(ui.unfolded)
        ui.activate()
        assertEquals("書ける|かける", ui.unfolded)
        ui.activate()
        assertNull(ui.unfolded)
        ui.focus = 2
        assertEquals("書ける", ui.focusedHead()?.expression)
        ui.activate()
        assertEquals(4, ui.stops.size)
        assertEquals("駆ける", ui.stops[2].hw?.expression)
        ui.focus = -1
        assertEquals("書ける", ui.focusedName())
        ui.reset()
        assertNull(ui.used)
    }

    @Test fun longerComesAboveShorter() {
        val stops = altStops(Alts(emptyList(), words("書"), emptyList(), words("書き込む")), emptySet(), false)
        assertEquals(listOf(LONGER, SHORTER), stops.map { it.group })
    }
}
