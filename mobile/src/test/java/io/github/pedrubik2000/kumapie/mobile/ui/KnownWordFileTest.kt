package io.github.pedrubik2000.kumapie.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KnownWordFileTest {
    @Test fun readsJitenAndPlainText() {
        val lines = sequenceOf("\uFEFFword,reading,rank", "\"本\",ほん,2", "本", " 犬 ", "猫\t3", "# notes", "")
        assertEquals(setOf("本", "犬", "猫"), parseKnownWords(lines))
    }
}
