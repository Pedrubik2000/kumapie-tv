package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkWordTest {
    @Test fun otherLanguagesMarksStayOut() {
        val keys = listOf("rufe an", "gehst", "en:give up", "気にする", "en:sushi寿司")
        assertEquals(listOf("気にする"), keys.mapNotNull { markWord(it) })
    }

    @Test fun numbersAndSignsStayJapanese() {
        val keys = listOf("3", "～", "ＫＯ", "gehst", "en:give up")
        assertEquals(listOf("3", "～", "ＫＯ"), keys.mapNotNull { markWord(it) })
    }
}
