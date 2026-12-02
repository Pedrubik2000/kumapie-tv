package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The hub sync's in-memory caches: reused while the files are the same, rebuilt when mtime / length / wal changed, never trusted for a fresh write. */
class DeviceCacheTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before @After fun clear() = DeviceCache.clear()

    private fun old(name: String, text: String, at: Long = 1_000_000L) = tmp.newFile(name).apply { writeText(text); setLastModified(at) }

    private fun snap() = DeviceCache.Snap(JSONObject(), emptyList(), emptyList())

    @Test fun sameFilesReuseTheSnapshot() {
        val db = old("a.db", "x")
        var built = 0
        val a = DeviceCache.snap(db) { built++; snap() }
        val b = DeviceCache.snap(db) { built++; snap() }
        assertSame(a, b)
        assertEquals(1, built)
    }

    @Test fun changedMtimeLengthOrWalRebuilds() {
        val db = old("a.db", "x")
        var built = 0
        fun get() = DeviceCache.snap(db) { built++; snap() }
        get()
        db.setLastModified(2_000_000L); get()
        assertEquals(2, built)
        db.writeText("xyz"); db.setLastModified(2_000_000L); get()
        assertEquals(3, built)
        val wal = old("a.db-wal", "w"); get()
        assertEquals(4, built)
        wal.writeText("ww"); wal.setLastModified(1_000_000L); get()
        assertEquals(5, built)
        get()
        assertEquals(5, built)
    }

    @Test fun aFreshWriteIsNeverCached() {
        val db = tmp.newFile("a.db").apply { writeText("x") }
        var built = 0
        DeviceCache.snap(db) { built++; snap() }
        DeviceCache.snap(db) { built++; snap() }
        assertEquals(2, built)
    }

    @Test fun nullBuildIsNotCached() {
        val db = old("a.db", "x")
        assertEquals(null, DeviceCache.snap(db) { null })
        assertTrue(DeviceCache.snap(db) { snap() } != null)
    }

    @Test fun writeSkipsIdenticalTextAndRewritesChangedText() {
        val f = old("events.json", "[]")
        assertFalse(DeviceCache.write(f, "[]"))
        assertEquals(1_000_000L, f.lastModified())
        assertTrue(DeviceCache.write(f, "[1]"))
        assertEquals("[1]", f.readText())
        assertFalse(DeviceCache.write(f, "[1]"))
        assertTrue(DeviceCache.write(File(tmp.root, "new.json"), "{}"))
    }

    @Test fun textIsReadAgainWhenTheFileChanged() {
        val f = old("events.json", "[1]")
        val a = DeviceCache.text(f)!!
        assertSame(a, DeviceCache.text(f))
        f.writeText("[1,2]"); f.setLastModified(3_000_000L)
        val b = DeviceCache.text(f)!!
        assertNotSame(a, b)
        assertEquals(2, b.array.length())
        f.delete()
        assertEquals(null, DeviceCache.text(f))
    }

    @Test fun unionIsReusedOnlyForTheSameInputs() {
        val stored = JSONArray()
        val s = DeviceCache.Snap(JSONObject(), listOf(JSONObject().put("id", 1)), emptyList())
        val a = DeviceCache.union(stored, listOf(s))
        assertSame(a, DeviceCache.union(stored, listOf(s)))
        assertNotSame(a, DeviceCache.union(JSONArray(), listOf(s)))
        assertEquals(1, DeviceCache.union(stored, listOf(s)).length())
    }

    @Test fun knownJsonIsRebuiltWhenTheSetOrTimeChanges() {
        val words = setOf("a")
        var built = 0
        fun get(w: Set<String>, t: Long) = DeviceCache.known("ja", w, t) { built++; JSONObject().put("time", t) }
        val a = get(words, 1)
        assertSame(a, get(words, 1))
        get(words, 2); get(setOf("a"), 2)
        assertEquals(3, built)
    }

    @Test fun cardedKeepsItsMadeWhileTheKeysAreTheSame() {
        val first = DeviceCache.ownCarded(null, "d", 100, listOf("b", "a"), emptyMap())
        val again = DeviceCache.ownCarded(first, "d", 200, listOf("a", "b"), emptyMap())
        assertEquals(100, again.getLong("made"))
        val more = DeviceCache.ownCarded(first, "d", 300, listOf("a", "b", "c"), emptyMap())
        assertEquals(300, more.getLong("made"))
        val forms = DeviceCache.ownCarded(first, "d", 400, listOf("a", "b"), mapOf("a" to listOf("x")))
        assertEquals(400, forms.getLong("made"))
    }
}
