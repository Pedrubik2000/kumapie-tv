package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardRemovalTest {
    @Test
    fun undoIsOpenForFiveSecondsAfterMining() {
        CardRemoval.mined(7, now = 100_000)
        assertTrue(CardRemoval.canUndo(now = 104_999))
        assertFalse(CardRemoval.canUndo(now = 105_001))
        assertFalse(CardRemoval.undo(now = 105_001))
    }

    @Test
    fun aRemovalNamesTheWordsSoThePlayerCanRepaintThem() {
        val before = CardRemoval.changed
        CardRemoval.done(listOf("犬[いぬ]"))
        assertEquals(setOf("犬[いぬ]"), CardRemoval.removed)
        assertEquals(before + 1, CardRemoval.changed)
    }
}
