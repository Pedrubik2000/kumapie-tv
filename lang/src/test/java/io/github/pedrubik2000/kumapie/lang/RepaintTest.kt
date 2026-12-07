package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Word
import org.junit.Assert.assertEquals
import org.junit.Test

class RepaintTest {
    private fun shown(p: Word, pc: Boolean, own: String?) = KnownWords.recolour(p, pc, own).shown

    @Test fun pcColoursKeepThePcsStatusForWordsWithoutACard() {
        assertEquals("k", shown(Word("k", "", card = "u"), pc = true, own = null))
        assertEquals("d", shown(Word("k", "", card = "d"), pc = true, own = null))
    }

    @Test fun ownColoursUseTheDevicesStatus() {
        assertEquals("k", shown(Word("u", "", card = "u"), pc = false, own = "k"))
        assertEquals("u", shown(Word("u", "", card = "u"), pc = false, own = null))
        assertEquals("b", shown(Word("u", "", card = "b"), pc = false, own = "k"))
        assertEquals("", KnownWords.recolour(Word("u", "", card = "u", forms = mapOf("届いた" to "u")), false, "k").forms!!["届いた"])
    }
}
