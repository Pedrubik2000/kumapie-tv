package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.data.unknownIn
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelTest {
    private fun cue(vararg segs: Pair<String, String?>) = Cue(0.0, 1.0, segs.map { Segment(it.first, it.second) })

    @Test fun spaced() {
        val words = mapOf(
            "gehst" to Word("k", "", card = "u"),
            "tante" to Word("u", "", card = "k"),
            "hier" to Word("u", "", card = "d"),
            "neu" to Word("u", "", card = "b"),
            "ja" to Word("u", "", card = "u", marked = true),
            "alt" to Word("u", ""),
        )
        val c = cue("Gehst" to "gehst", " " to null, "gehst" to "gehst", "Tante" to "tante", "hier" to "hier", "neu" to "neu", "ja" to "ja", "alt" to "alt")
        assertEquals(3, unknownIn(listOf(c), words))
    }

    @Test fun japanese() {
        val words = mapOf("届く" to Word("u", "", card = "k", forms = mapOf("届いた" to "u", "届く" to "k", "届かない" to "b")))
        val c = cue("届いた" to "届く", "届く" to "届く", "届かない" to "届く", "届いた" to "届く")
        assertEquals(0, unknownIn(listOf(c), words))
        val noLemma = mapOf("躱す" to Word("u", "", card = "u", forms = mapOf("躱した" to "k", "躱し" to "u", "躱す" to "u")))
        assertEquals(1, unknownIn(listOf(cue("躱した" to "躱す", "躱し" to "躱す", "躱す" to "躱す")), noLemma))
    }
}
