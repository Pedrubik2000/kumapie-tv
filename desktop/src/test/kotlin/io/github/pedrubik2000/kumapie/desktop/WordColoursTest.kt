package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.WordFacts
import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class WordColoursTest {
    @Test
    fun rule() {
        assertEquals("k", WordColours.status("x", true, "d", null, false) { false })
        assertEquals("d", WordColours.status("x", null, "d", null, false) { false })
        assertEquals("u", WordColours.status("x", false, null, WordFacts(null, true, false), true) { true })
        assertEquals("k", WordColours.status("x", null, null, WordFacts(1.0, true, false), true) { false })
        assertEquals("u", WordColours.status("x", null, null, WordFacts(null, false, false), false) { false })
        assertEquals("k", WordColours.status("x", null, null, null, true) { true })
        assertEquals("b", WordColours.status("x", null, null, null, true) { false })
    }

    @Test
    fun realText() {
        val model = Japanese.model.takeIf { it.isReady } ?: return
        val db = File.createTempFile("colours", ".db").apply { delete(); deleteOnExit() }
        val srs = Srs(JdbcSqlDb(db), "T")
        srs.rate(srs.addCard("猫", "", "cat", null, null, null).id, 1, now = System.currentTimeMillis() - 30 * Srs.DAY)
        srs.addCard("犬", "", "dog", null, null, null)
        srs.rate(srs.addCard("鳥", "", "bird", null, null, null).id, 3)
        srs.rate(srs.addCard("", "パンを食べる", "eat", null, null, null).id, 3)
        srs.rate(srs.addCard("蛇", "", "snake", null, null, null, tags = "kumapie::removed ${Srs.DELETED}").id, 3)
        val text = "猫と犬と鳥と魚を食べた蛇"
        val rows = WordColours.rows(text, srs, model)
        val got = (0 until rows.length()).map { rows.getJSONArray(it) }.associate { r -> text.substring(r.getInt(0), r.getInt(0) + r.getInt(1)) to r.getString(2) }
        println("colours: $got")
        assertEquals("d", got["猫"])
        assertEquals("b", got["犬"])
        assertEquals("k", got["鳥"])
        assertEquals("u", got["魚"])
        assertEquals("k", got["食べた"])
        assertEquals("k", got["蛇"])
    }
}
