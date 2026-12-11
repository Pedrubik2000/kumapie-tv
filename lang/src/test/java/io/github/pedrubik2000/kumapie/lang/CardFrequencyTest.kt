package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardFrequencyTest {
    private fun term(reading: String, vararg f: Pair<String, String>) = YomitanDictionaries.Term("食べる", reading, emptyList(), f.toList(), emptyList())

    @Test fun ranksTakeTheMatchingReadingAndSkipKanaOnlyRanksOfKanjiWords() {
        val terms = listOf(term("たべる", "JPDB" to "500, 90㋕", "BCCWJ" to "1200"), term("くべる", "JPDB" to "7"))
        assertEquals(mapOf("JPDB" to 500, "BCCWJ" to 1200), CardFrequency.ranks(terms, "食べる", "たべる"))
    }

    @Test fun orderPicksTheRank() {
        val r = linkedMapOf("JPDB" to 500, "BCCWJ" to 1500)
        assertEquals(500, CardFrequency.rank(r, CardFrequency.FOLLOW))
        assertEquals(1500, CardFrequency.rank(r, "dict:BCCWJ"))
        assertEquals(1000, CardFrequency.rank(r, "average"))
        assertEquals(750, CardFrequency.rank(r, "harmonic"))
        assertNull(CardFrequency.rank(r, CardFrequency.MINED))
        assertNull(CardFrequency.rank(emptyMap(), CardFrequency.FOLLOW))
    }

    @Test fun limitsComeFromTheSyncedSettingNames() {
        assertEquals("shared.review.new_per_day", SettingsSync.name(SettingsSync.NEW_PER_DAY))
        assertEquals(SettingsSync.NEW_ORDER, SettingsSync.key("shared.review.new_order"))
    }
}
