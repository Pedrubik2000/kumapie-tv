package io.github.pedrubik2000.kumapie.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class CardsToTest {
    @Test
    fun mediaBecomesAnkiSoundAndIsStoredOnce() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        File(dir, "a.ogg").writeText("x")
        File(dir, "p.jpg").writeText("y")
        val stored = mutableListOf<String>()
        assertEquals("[sound:a.ogg]", CardsTo.anki("[audio:a.ogg]", dir) { stored += it.name })
        assertEquals("<img src=\"p.jpg\">", CardsTo.anki("<img src=\"p.jpg\">", dir) { stored += it.name })
        assertEquals("plain", CardsTo.anki("plain", dir) { stored += it.name })
        assertEquals("[sound:gone.ogg]", CardsTo.anki("[audio:gone.ogg]", dir) { stored += it.name })
        assertEquals(listOf("a.ogg", "p.jpg"), stored)
        dir.deleteRecursively()
    }
}
