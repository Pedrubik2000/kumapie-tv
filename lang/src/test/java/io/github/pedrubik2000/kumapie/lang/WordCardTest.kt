package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class WordCardTest {
    @Test fun fittingSenseBeforeThePcsMeaning() {
        assertEquals(3, WordChoices.pick(3))
        assertEquals(0, WordChoices.pick(-1))
    }

    @Test fun shortDictNames() {
        assertEquals("Sankoku EN", WordChoices.shortDictName("sankoku8-gpt-5.6-luna en-jp"))
        assertEquals("Daijirin ES", WordChoices.shortDictName("daijirin4-gpt-6-luna es-jp"))
        assertEquals("JMdict ES", WordChoices.shortDictName("JMdict (Spanish) [2026-10-30]"))
        assertEquals("JMdict", WordChoices.shortDictName("JMdict [2026-11-21]"))
        assertEquals("Jitendex", WordChoices.shortDictName("Jitendex.org [2026-10-03]"))
        assertEquals("JMdict", WordChoices.shortDictName("JMdict"))
        assertEquals("大辞林", WordChoices.shortDictName("大辞林"))
    }
}
