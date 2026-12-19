package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HdSyncTest {
    private val file = JSONObject()
        .put("hd.g.theme", JSONObject().put("v", "dark").put("t", 5L).put("by", "Tab-aaaaaa"))
        .put(HdSync.SORT, JSONObject().put("v", "JPDB").put("t", 7L).put("by", "PC-bbbbbb"))
        .put("other", JSONObject().put("v", 1).put("t", 1L).put("by", "x"))
    private val given = mutableListOf<JSONObject>()
    private var reads = 0

    @After fun tearDown() { HdSync.store = null; HdSync.changed = {} }

    private fun wire() {
        HdSync.store = { theirs ->
            reads++
            if (theirs.length() > 0) given += theirs
            for (n in theirs.keys()) if (theirs.getJSONObject(n).getLong("t") > (file.optJSONObject(n)?.optLong("t") ?: -1L)) file.put(n, theirs.getJSONObject(n))
            JSONObject(file.toString())
        }
        HdSync.sortDictionary(0)
    }

    @Test fun outgoingCarriesEachHachidoriNameWithItsOwnStamp() {
        wire()
        val out = JSONObject().put("kumapie.slow", JSONObject())
        HdSync.outgoing(out)
        assertEquals(setOf("kumapie.slow", "shared.hd.g.theme", "shared.${HdSync.SORT}"), out.keys().asSequence().toSet())
        assertEquals(5L, out.getJSONObject("shared.hd.g.theme").getLong("t"))
        assertEquals("Tab-aaaaaa", out.getJSONObject("shared.hd.g.theme").getString("by"))
    }

    @Test fun popupSizeStaysOnItsDevice() {
        wire()
        HdSync.setPopupOption("popupWidthPx", 700, 10L)
        assertEquals(700, file.getJSONObject("hd.p.ja.popupWidthPx").getInt("v"))
        val out = JSONObject()
        HdSync.outgoing(out)
        assertTrue(out.keys().asSequence().none { "popupWidthPx" in it })
        HdSync.incoming(JSONObject().put("shared.hd.p.ja.popupHeightPx", JSONObject().put("v", 300).put("t", 99L).put("by", "PC-bbbbbb")))
        assertTrue(!file.has("hd.p.ja.popupHeightPx"))
    }

    @Test fun incomingHandsExactlyTheHachidoriNamesToTheStore() {
        wire()
        var told = 0
        HdSync.changed = { told++ }
        given.clear()
        HdSync.incoming(JSONObject().put("shared.hd.g.theme", JSONObject().put("v", "light").put("t", 9L).put("by", "PC-bbbbbb"))
            .put("shared.rd_token", JSONObject().put("v", "x")).put("kumapie.slow", JSONObject().put("v", true)))
        assertEquals(1, given.size)
        assertEquals(setOf("hd.g.theme"), given[0].keys().asSequence().toSet())
        assertEquals(9L, given[0].getJSONObject("hd.g.theme").getLong("t"))
        assertEquals(1, told)
        HdSync.incoming(JSONObject().put("shared.rd_token", JSONObject().put("v", "x")))
        assertEquals(1, given.size)
    }

    @Test fun incomingTellsOnlyWhenTheStoreTookSomethingNewer() {
        wire()
        var told = 0
        HdSync.changed = { told++ }
        fun theme(t: Long) = JSONObject().put("shared.hd.g.theme", JSONObject().put("v", "light").put("t", t).put("by", "PC-bbbbbb"))
        HdSync.incoming(theme(9L))
        assertEquals(1, told)
        HdSync.incoming(theme(9L))
        HdSync.incoming(theme(3L))
        assertEquals(1, told)
        HdSync.incoming(theme(10L))
        assertEquals(2, told)
    }

    @Test fun theStoreKnowsAMergeComesFromASyncOnlyWhileItRuns() {
        var during: Boolean? = null
        HdSync.store = { theirs -> if (theirs.length() > 0) during = HdSync.receiving; JSONObject(theirs.toString()) }
        assertEquals(false, HdSync.receiving)
        HdSync.incoming(JSONObject().put("shared.hd.g.theme", JSONObject().put("v", "light").put("t", 9L).put("by", "PC-bbbbbb")))
        assertEquals(true, during)
        assertEquals(false, HdSync.receiving)
    }

    @Test fun aDeviceWithoutTheStoreSkipsThem() {
        val out = JSONObject()
        HdSync.outgoing(out)
        HdSync.incoming(JSONObject().put("shared.hd.g.theme", JSONObject().put("v", "light").put("t", 9L)))
        assertEquals(0, out.length())
        assertNull(HdSync.sortDictionary(100_000))
    }

    @Test fun theFrequencySortingDictionaryIsRead() {
        wire()
        assertEquals("JPDB", HdSync.sortDictionary(200_000))
        assertTrue(reads > 0)
        assertEquals(900, CardFrequency.rank(linkedMapOf("BCCWJ" to 100, "JPDB" to 900), CardFrequency.FOLLOW, HdSync.sortDictionary(200_001)))
    }
}
