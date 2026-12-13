package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PersonalEditTest {
    @Test
    fun ownWordNeedsAMeaningAndKeepsItsReading() {
        assertNull(PersonalEdit.entry("壬氏", "", "じんし", " "))
        val e = PersonalEdit.entry(" 壬氏 ", "", " じんし ", " Jinshi ")!!
        assertEquals(listOf("ja", "壬氏", "", "じんし", "Jinshi"), listOf(e.lang, e.text, e.target, e.reading, e.meaning))
    }

    @Test
    fun aWordSameAsAnotherDropsItsOwnMeaning() {
        val e = PersonalEdit.entry("可可阿", " カカオ ", "x", "y")!!
        assertEquals(listOf("カカオ", "", ""), listOf(e.target, e.reading, e.meaning))
        assertNull(PersonalEdit.entry("カカオ", "カカオ", "", ""))
        assertNull(PersonalEdit.entry("  ", "カカオ", "", ""))
    }
}
