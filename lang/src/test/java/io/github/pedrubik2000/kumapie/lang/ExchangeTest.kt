package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.DeviceFile.objects
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExchangeTest {
    private val files = DeviceFileTest()
    private val dir = java.nio.file.Files.createTempDirectory("exchange").toFile()
    private val bookmark = File(dir, "bookmark.json")

    @After fun clean() { dir.deleteRecursively() }

    private class DevSide(val dev: DeviceFileTest.Dev) : Exchange.Side {
        override val device get() = dev.name
        override fun hasEvents() = true
        override fun parts() = dev.parts
        override fun carded() = dev.carded
        override fun payload() = JSONObject(dev.export().toString())
        override fun plan(answer: JSONObject) = dev.plan(answer)
        override fun apply(plan: DeviceFile.Plan, answer: JSONObject) = dev.take(plan, answer)
    }

    private inner class Hub {
        val dev = files.tablet()
        val sent = mutableListOf<JSONObject>()
        var store = newStore()
        fun newStore() = HubStore(File(dir, "store.json").apply { delete() }, dev.name, app = SyncProtocol.KUMAPIE)
        fun answer(body: ByteArray): JSONObject {
            val req = JSONObject(String(body))
            sent += JSONObject(req.toString())
            return KumapieHub.merge(DevSide(dev), store, req) {}
        }
    }

    private fun exchange(tv: DeviceFileTest.Dev, hub: Hub, during: () -> Unit = {}) =
        Exchange(DevSide(tv), bookmark) { during(); hub.answer(it) }.run(hub.dev.name)

    private fun ids(a: JSONArray) = a.objects().map { it.getLong("id") }.sorted()

    @Test fun bothEndWithEveryEventAndTheSecondRoundSendsNone() {
        val tv = files.chromecast()
        val hub = Hub()
        assertTrue(exchange(tv, hub).plan.changes)
        assertEquals(2, hub.sent[0].getJSONArray("events").length())
        assertEquals(listOf(1_000_000L, 2_000_000L, 3_000_000L), ids(tv.events))
        assertEquals(ids(tv.events), ids(hub.dev.events))
        assertTrue(JSONObject(bookmark.readText()).has("upto"))
        assertFalse(exchange(tv, hub).plan.changes)
        assertEquals(0, hub.sent[1].getJSONArray("events").length())
    }

    @Test fun failedSettingsWriteRetriesWithoutRepeatingReviews() {
        val tv = files.chromecast()
        val hub = Hub()
        exchange(tv, hub)
        val before = bookmark.readText()
        hub.dev.events.put(files.event(4_000_000, "ja|retry"))
        val events = ids(hub.dev.events)
        val prefs = SetupBundleTest.Prefs(mapOf("seek_step" to 5))
        val state = File(dir, "settings.json")
        val blocker = File(dir, "settings.json.part")
        assertTrue(blocker.mkdir())
        val side = object : Exchange.Side by DevSide(tv) {
            override fun settle(answer: JSONObject) {
                SettingsSync.incoming(prefs, state, answer.getJSONObject("settings"))
            }
        }
        fun runSync() = Exchange(side, bookmark) {
            hub.answer(it).put("settings", JSONObject().put("kumapie.seek_step", JSONObject().put("v", 10).put("t", 42).put("by", "hub")))
        }.run(hub.dev.name)
        val failure = runCatching { runSync() }
        assertTrue(failure.exceptionOrNull() is java.io.IOException)
        assertTrue(!SettingsSync.took("seek_step"))
        assertEquals(before, bookmark.readText())
        assertEquals(events, ids(tv.events))
        assertTrue(blocker.delete())
        runSync()
        assertEquals(42L, JSONObject(state.readText()).getJSONObject("kumapie.seek_step").getLong("t"))
        assertEquals(hub.sent[1].getJSONObject("since").getLong("seq"), hub.sent[2].getJSONObject("since").getLong("seq"))
        assertEquals(events, ids(tv.events))
        assertEquals(events, ids(hub.dev.events))
    }

    @Test fun aFailedAnswerLeavesTheBookmarkAsItWas() {
        val tv = files.chromecast()
        val hub = Hub()
        exchange(tv, hub)
        val before = bookmark.readText()
        assertTrue(runCatching { Exchange(DevSide(tv), bookmark) { error("timeout") }.run(hub.dev.name) }.isFailure)
        assertEquals(before, bookmark.readText())
        exchange(tv, hub)
        assertEquals(0, hub.sent[1].getJSONArray("events").length())
    }

    @Test fun anOldEventArrivingDuringAnExchangeIsSentNextTime() {
        val tv = files.chromecast()
        val hub = Hub()
        exchange(tv, hub)
        exchange(tv, hub) { tv.events.put(files.event(1_500_000, "ja|鳥\tとり")) }
        assertFalse(1_500_000L in ids(hub.dev.events))
        exchange(tv, hub)
        assertEquals(4, hub.sent[2].getJSONArray("events").length())
        assertTrue(1_500_000L in ids(hub.dev.events))
    }

    @Test fun aResetHubGetsEverythingAgainOneRoundLater() {
        val tv = files.chromecast()
        val hub = Hub()
        exchange(tv, hub)
        hub.store = hub.newStore()
        exchange(tv, hub)
        assertFalse(JSONObject(bookmark.readText()).has("upto"))
        exchange(tv, hub)
        assertEquals(3, hub.sent[2].getJSONArray("events").length())
    }
}
