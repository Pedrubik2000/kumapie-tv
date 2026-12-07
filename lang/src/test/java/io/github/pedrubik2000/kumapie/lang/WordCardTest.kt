package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class WordCardTest {
    @Test fun fittingSenseBeforeThePcsMeaning() {
        assertEquals(3, WordCard.pick(3))
        assertEquals(0, WordCard.pick(-1))
    }

    @Test fun shortDictNames() {
        assertEquals("Sankoku EN", WordCard.shortDictName("sankoku8-gpt-5.6-luna en-jp"))
        assertEquals("Daijirin ES", WordCard.shortDictName("daijirin4-gpt-6-luna es-jp"))
        assertEquals("JMdict ES", WordCard.shortDictName("JMdict (Spanish) [2026-10-30]"))
        assertEquals("JMdict", WordCard.shortDictName("JMdict [2026-11-21]"))
        assertEquals("Jitendex", WordCard.shortDictName("Jitendex.org [2026-10-03]"))
        assertEquals("JMdict", WordCard.shortDictName("JMdict"))
        assertEquals("大辞林", WordCard.shortDictName("大辞林"))
    }
}
