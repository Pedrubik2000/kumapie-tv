package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.data.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordCardLogicTest {
    @Test fun bottomRowByCardState() {
        assertEquals(CardKind.ADD, cardKind(null, false))
        assertEquals(CardKind.ADD, cardKind("u", false))
        assertEquals(CardKind.RATE, cardKind("d", false))
        assertEquals(CardKind.RATE, cardKind("b", false))
        assertEquals(CardKind.RATE, cardKind("k", true))
        assertEquals(CardKind.KNOWN, cardKind("u", true))
    }

    @Test fun particlesOpenNoCard() {
        assertFalse(opensCard("の", Lang.JAPANESE))
        assertFalse(opensCard("？", Lang.JAPANESE))
        assertTrue(opensCard("今日", Lang.JAPANESE))
    }
}
