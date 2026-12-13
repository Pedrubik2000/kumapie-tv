package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadParsedTest {
    @Test
    fun missingIsNullGoodParsesBadThrowsAndKeepsACopy() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val f = File(dir, "prefs.json")
        assertNull(f.readParsed(tries = 1) { JSONObject(it) })
        f.writeText("""{"a":1}""")
        assertEquals(1, f.readParsed(tries = 1) { JSONObject(it) }!!.getInt("a"))
        f.writeText("""{"a":""")
        val failed = runCatching { f.readParsed(tries = 2) { JSONObject(it) } }
        assertTrue(failed.isFailure)
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("prefs.json.unreadable-") && it.readText() == """{"a":""" })
        dir.deleteRecursively()
    }
}
