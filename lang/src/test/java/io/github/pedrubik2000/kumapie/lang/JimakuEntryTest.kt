package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Jimaku
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JimakuEntryTest {
    private val entries = listOf(JSONObject().put("id", 5817).put("name", "Inu x Boku SS Special"), JSONObject().put("id", 392).put("name", "Inu x Boku SS"))
    private fun files(id: Int) = when (id) {
        5817 -> listOf("Inu x Boku SS Special - 13.srt" to "u13")
        else -> (1..12).map { "Inu x Boku SS - %02d.srt".format(it) to "e$it" }
    }.let { Jimaku.rank(it, EPISODE) }

    @Test fun exactNameWinsOverTheSpecialListedFirst() {
        val seen = LinkedHashMap<Int, String>()
        val got = Jimaku.walk(entries, "Inu x Boku SS", EPISODE, seen, ::files)
        assertEquals(listOf("Inu x Boku SS - 01.srt" to "e1"), got)
        assertEquals(listOf(392), seen.keys.toList())
    }

    @Test fun walkContinuesPastAnEntryWithoutTheEpisode() {
        val seen = LinkedHashMap<Int, String>()
        val got = Jimaku.walk(entries, "something else", EPISODE, seen, ::files)
        assertEquals("e1", got?.single()?.second)
        assertEquals(listOf(5817, 392), seen.keys.toList())
    }

    @Test fun zipOnlyEntryLosesToOneWithTheEpisodeFile() {
        val pack = listOf("pack.zip" to "z")
        val got = Jimaku.walk(entries, "Inu x Boku SS Special", EPISODE, LinkedHashMap()) { if (it == 5817) pack else files(it) }
        assertEquals("e1", got?.single()?.second)
        assertEquals(pack, Jimaku.walk(entries.take(1), "x", EPISODE, LinkedHashMap()) { pack })
    }

    @Test fun noEntryHasTheEpisode() {
        val seen = LinkedHashMap<Int, String>()
        assertNull(Jimaku.walk(entries, "Inu x Boku SS", EPISODE, seen) { emptyList() })
        assertEquals("Jimaku: Inu x Boku SS has no file for episode 1", Jimaku.noFile(seen.values.first(), EPISODE))
    }

    @Test fun namesFoldCrossSignCaseAndWidth() {
        assertTrue(Jimaku.same("Inu × Boku SS", "inu x boku ss"))
        assertTrue(Jimaku.same("ＩＮＵ x Boku SS!", "Inu x Boku SS"))
        assertTrue(Jimaku.same("妖狐×僕SS", "妖狐x僕ss"))
        assertTrue(!Jimaku.same("Inu x Boku SS Special", "Inu x Boku SS"))
    }

    private companion object { const val EPISODE = 1 }
}
