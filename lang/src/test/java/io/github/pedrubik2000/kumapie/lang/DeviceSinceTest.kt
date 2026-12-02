package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A kumapie client's `since`: saved from a fully applied hub answer, sent back to that hub only, never without events.json. */
class DeviceSinceTest {
    private val answer = JSONObject().put("seq", JSONObject().put("epoch", "e1").put("top", 42)).put("parts", JSONObject().put("p:tab", 3))

    @Test fun savedThenSentToTheSameHub() {
        val saved = DeviceSince.sinceSaved(answer, "Tab")!!
        val since = DeviceSince.sinceFor(JSONObject(saved.toString()), "Tab", haveEvents = true)!!
        assertEquals("e1", since.getString("epoch"))
        assertEquals(42L, since.getLong("seq"))
        assertEquals(3, since.getJSONObject("parts").getInt("p:tab"))
    }

    @Test fun nothingForAnotherHubOrWithoutEvents() {
        val saved = DeviceSince.sinceSaved(answer, "Tab")
        assertNull(DeviceSince.sinceFor(saved, "Phone", haveEvents = true))
        assertNull(DeviceSince.sinceFor(saved, "Tab", haveEvents = false))
        assertNull(DeviceSince.sinceFor(null, "Tab", haveEvents = true))
    }

    @Test fun noPartVersionsWhenAPartIsMissingHere() {
        val since = DeviceSince.sinceFor(DeviceSince.sinceSaved(answer, "Tab"), "Tab", haveEvents = true) { false }!!
        assertEquals(42L, since.getLong("seq"))
        assertEquals(false, since.has("parts"))
    }

    private fun events(vararg ids: Long) = org.json.JSONArray().apply { ids.forEach { put(JSONObject().put("id", it).put("key", "ja|k").put("time", it / 1000).put("ease", 3)) } }

    @Test fun uploadsOnlyFromTheCutWhileNothingOlderAppeared() {
        val saved = DeviceSince.sinceSaved(answer, "Tab", 100L to DeviceSince.older(events(10, 20), 100L))!!
        val since = DeviceSince.sinceFor(saved, "Tab", haveEvents = true)
        val sent = DeviceSince.eventsToSend(events(10, 20, 100, 150), saved, since)
        assertEquals(listOf(100L, 150L), (0 until sent.length()).map { sent.getJSONObject(it).getLong("id") })
    }

    @Test fun uploadsEverythingWhenAnOlderEventAppearedOrNoSince() {
        val saved = DeviceSince.sinceSaved(answer, "Tab", 100L to DeviceSince.older(events(10, 20), 100L))!!
        val since = DeviceSince.sinceFor(saved, "Tab", haveEvents = true)
        assertEquals(4, DeviceSince.eventsToSend(events(5, 10, 20, 150), saved, since).length())
        assertEquals(3, DeviceSince.eventsToSend(events(10, 20, 150), saved, null).length())
        assertEquals(3, DeviceSince.eventsToSend(events(10, 20, 150), DeviceSince.sinceSaved(answer, "Tab"), since).length())
    }

    @Test fun anOldEventSwappedForAnotherStillUploadsEverything() {
        val saved = DeviceSince.sinceSaved(answer, "Tab", 100L to DeviceSince.older(events(10, 20), 100L))!!
        val since = DeviceSince.sinceFor(saved, "Tab", haveEvents = true)
        assertEquals(3, DeviceSince.eventsToSend(events(10, 30, 150), saved, since).length())
    }

    @Test fun uploadsOwnPartAndPartsTheHubLacks() {
        val all = JSONObject().put("tab", JSONObject()).put("phone", JSONObject()).put("pc", JSONObject())
        val sent = DeviceSince.onlyNew(all, "p", JSONObject().put("p:tab", 3).put("p:phone", 2), "tab")
        assertEquals(setOf("tab", "pc"), sent.keys().asSequence().toSet())
    }

    @Test fun theCutIsInEventIdUnits() {
        val ms = 1_796_000_000_000L
        val cut = DeviceSince.idAt(ms)
        assertEquals(ms * 1000, cut)
        assertEquals(true, kumahub.srs.Srs.newId(ms) >= cut && kumahub.srs.Srs.newId(ms - 1) < cut)
    }

    @Test fun leavesOutWhatIsTheSameAsLastTime() {
        fun pay(words: String) = JSONObject().put("known", JSONObject().put("ja", words)).put("fsrs", JSONObject())
            .put("progress", JSONObject().put("tab", JSONObject().put("w", 1)).put("pc", JSONObject())).put("carded", JSONObject().put("tab", JSONObject()))
        val old = DeviceSince.digests(pay("a b"), "tab")
        val p = pay("a b c")
        assertEquals(true, DeviceSince.dropSame(p, "tab", DeviceSince.digests(p, "tab"), old))
        assertEquals(true, p.has("known"))
        assertEquals(false, p.has("fsrs"))
        assertEquals(setOf("pc"), p.getJSONObject("progress").keys().asSequence().toSet())
        assertEquals(0, p.getJSONObject("carded").length())
        val q = pay("a b")
        assertEquals(false, DeviceSince.dropSame(q, "tab", DeviceSince.digests(q, "tab"), null))
        assertEquals(true, q.has("fsrs"))
    }

    @Test fun anOldHubWithoutSeqSavesNothing() = assertNull(DeviceSince.sinceSaved(JSONObject(), "Tab"))
}
