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

    @Test fun foldedRowsShowTwoThenMore() {
        assertEquals(listOf(1, 2, 3) to 0, folded(listOf(1, 2, 3), false))
        assertEquals(listOf(1, 2) to 2, folded(listOf(1, 2, 3, 4), false))
        assertEquals(listOf(1, 2, 3, 4) to 0, folded(listOf(1, 2, 3, 4), true))
    }

    @Test fun shorterPiecesLongestFirst() = assertEquals(listOf("今日", "今"), shorterPieces("今日は"))

    @Test fun particlesOpenNoCard() {
        assertFalse(opensCard("の", Lang.JAPANESE))
        assertFalse(opensCard("？", Lang.JAPANESE))
        assertTrue(opensCard("今日", Lang.JAPANESE))
    }

    @Test fun suspectMatchOnlyWhenNotTheWordOrItsLemma() {
        assertTrue(matchMayBeWrong("こんにちは", "今日は", "今日は!"))
        assertFalse(matchMayBeWrong("食べる", "食べた", "食べる"))
    }
}
