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

    @Test fun aCarriedSnapshotServesOnlyWhileTheFilesAreUnsettled() {
        val db = tmp.newFile("c.db").apply { writeText("x") } // just written: unsettled
        val old = DeviceCache.Snap(JSONObject(), listOf(JSONObject().put("id", 1)), emptyList())
        var dumps = 0
        DeviceCache.carry(db, old) { dumps++; JSONObject().put("fresh", true) }
        val c = DeviceCache.snap(db) { error("rebuilt") }!!
        assertSame(old.events, c.events)
        assertSame(old.cards, c.cards)
        assertEquals(0, dumps)
        assertEquals(true, c.dump.getBoolean("fresh"))
        var built = 0 // the same files, settled now: a real rebuild
        DeviceCache.snap(db, System.currentTimeMillis() + DeviceCache.RACY + 1) { built++; snap() }
        assertEquals(1, built)
    }

    @Test fun onlyTheSnapshotTheFilesStillHoldIsCurrent() {
        val db = old("d.db", "x")
        val a = DeviceCache.snap(db) { snap() }!!
        assertEquals(true, DeviceCache.current(db, a))
        assertEquals(false, DeviceCache.current(db, snap()))
        db.appendText("y") // a rating since: not current, no carry
        assertEquals(false, DeviceCache.current(db, a))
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

    @Test fun cardedIsRebuiltWhenAnInputIsAnotherObject() {
        val snap = Any()
        var built = 0
        fun get(vararg k: Any?) = DeviceCache.carded(k.toList(), "tab") { built++; JSONObject() }
        val a = get(snap, null, "tab")
        assertSame(a, get(snap, null, String("tab".toCharArray())))
        get(Any(), null, "tab"); get(snap, null, "phone")
        assertEquals(3, built)
    }

    @Test fun cardedKeepsTheOldMadeWhenOnlyMadeChanged() {
        var made = 1L
        var keys = listOf("ja|a")
        fun get() = DeviceCache.carded(listOf(Any()), "tab") { JSONObject().put("tab", JSONObject().put("made", made++).put("keys", JSONArray(keys))) }
        assertEquals(1L, get().getJSONObject("tab").getLong("made"))
        assertEquals(1L, get().getJSONObject("tab").getLong("made"))
        keys = listOf("ja|a", "ja|b")
        assertEquals(3L, get().getJSONObject("tab").getLong("made"))
    }

    @Test fun parsedIsReusedUntilTheFileChanges() {
        val f = old("k.json", "1")
        var parsed = 0
        fun get() = DeviceCache.parsed(f) { parsed++; it.toInt() }
        assertEquals(1, get()); assertEquals(1, get()); assertEquals(1, parsed)
        f.writeText("22"); f.setLastModified(2_000_000L)
        assertEquals(22, get()); assertEquals(2, parsed)
        f.delete()
        assertEquals(null, get())
    }

    @Test fun unionIsTheSameArrayWhenNothingIsNew() {
        fun e(id: Long) = JSONObject().put("id", id).put("key", "k").put("time", id).put("ease", 3)
        val a = JSONArray().put(e(1)).put(e(2))
        assertSame(a, DeviceFile.union(a, listOf(e(2))))
        assertSame(a, DeviceFile.union(a, emptyList()))
        val more = DeviceFile.union(a, listOf(e(3), e(0)))
        assertEquals(listOf(0L, 1L, 2L, 3L), (0 until more.length()).map { more.getJSONObject(it).getLong("id") })
    }
}
