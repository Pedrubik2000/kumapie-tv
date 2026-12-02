package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A kumapie client's `since`: saved from a fully applied hub answer, sent back to that hub only, never without events.json. */
class DeviceSinceTest {
    private val answer = JSONObject().put("seq", JSONObject().put("epoch", "e1").put("top", 42)).put("parts", JSONObject().put("p:tab", 3))

    @Test fun savedThenSentToTheSameHub() {
        val saved = DeviceSync.sinceSaved(answer, "Tab")!!
        val since = DeviceSync.sinceFor(JSONObject(saved.toString()), "Tab", haveEvents = true)!!
        assertEquals("e1", since.getString("epoch"))
        assertEquals(42L, since.getLong("seq"))
        assertEquals(3, since.getJSONObject("parts").getInt("p:tab"))
    }

    @Test fun nothingForAnotherHubOrWithoutEvents() {
        val saved = DeviceSync.sinceSaved(answer, "Tab")
        assertNull(DeviceSync.sinceFor(saved, "Phone", haveEvents = true))
        assertNull(DeviceSync.sinceFor(saved, "Tab", haveEvents = false))
        assertNull(DeviceSync.sinceFor(null, "Tab", haveEvents = true))
    }

    @Test fun noPartVersionsWhenAPartIsMissingHere() {
        val since = DeviceSync.sinceFor(DeviceSync.sinceSaved(answer, "Tab"), "Tab", haveEvents = true) { false }!!
        assertEquals(42L, since.getLong("seq"))
        assertEquals(false, since.has("parts"))
    }

    @Test fun anOldHubWithoutSeqSavesNothing() = assertNull(DeviceSync.sinceSaved(JSONObject(), "Tab"))
}
