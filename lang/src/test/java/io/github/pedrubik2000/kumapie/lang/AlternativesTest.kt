package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlternativesTest {
    @Test fun foldedRowsShowTwoThenMore() {
        assertEquals(listOf(1, 2, 3) to 0, folded(listOf(1, 2, 3), false))
        assertEquals(listOf(1, 2) to 2, folded(listOf(1, 2, 3, 4), false))
        assertEquals(listOf(1, 2, 3, 4) to 0, folded(listOf(1, 2, 3, 4), true))
    }

    @Test fun shorterPiecesLongestFirst() = assertEquals(listOf("今日", "今"), shorterPieces("今日は"))

    @Test fun suspectMatchOnlyWhenNotTheWordOrItsLemma() {
        assertTrue(matchMayBeWrong("こんにちは", "今日は", "今日は!"))
        assertFalse(matchMayBeWrong("食べる", "食べた", "食べる"))
    }

    @Test fun noAlternativesIsNone() {
        assertTrue(Alts(emptyList(), emptyList(), emptyList()).none)
        assertFalse(Alts(emptyList(), listOf(Headword("今", "いま", emptyList())), emptyList()).none)
    }
}
