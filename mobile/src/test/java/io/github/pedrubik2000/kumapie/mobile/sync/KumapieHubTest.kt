package io.github.pedrubik2000.kumapie.mobile.sync

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.KumapieHub
import io.github.pedrubik2000.kumapie.lang.Progress
import kumahub.srs.PeerSync
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** kumapie as a hub on KumaHub's HubServer + HubStore, against the real DeviceFiles (Robolectric): one /sync over HTTP and the pieces around it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KumapieHubTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val secret = "4f".repeat(32)
    private lateinit var store: HubStore

    @Before fun setUp() {
        File(ctx.filesDir, "hub").deleteRecursively()
        store = KumapieHub.store(ctx)
    }

    private fun request(device: String, app: String?, cards: Boolean) = JSONObject().put("format", "kumapie-device-1").put("device", device).put("model", "SM-T970").put("label", "Galaxy Tab S7+")
        .put("person", Cards.get(ctx).srs.person()).put("made", System.currentTimeMillis()).apply { app?.let { put("app", it) } }
        .put("progress", JSONObject().put(device, JSONObject().put("pos", JSONObject()).put("watch", JSONObject()).put("lookups", JSONObject())
            .put("marked", JSONObject().put("犬", JSONArray().put(true).put(1_700_000_000L)))))
        .put("known", JSONObject().put("ja", JSONObject().put("time", 1_700_000_000L).put("words", JSONArray(listOf("犬", "猫")))))
        .put("personal", JSONArray()).put("streams", JSONObject())
        .put("events", JSONArray().put(JSONObject().put("id", 1_700_000_000_123L).put("key", "ja|犬").put("time", 1_700_000_000L).put("ease", 3).put("device", device)))
        .put("carded", JSONObject()).apply {
            if (cards) put("cards", JSONObject().put("ja", JSONObject().put("cards", JSONArray().put(JSONObject().put("id", 7).put("word", "犬").put("modified", 5)))))
        }

    private fun post(path: String, body: ByteArray, device: String?, sig: String?, port: Int): Triple<Int, String, String?> =
        (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).run {
            requestMethod = "POST"; doOutput = true; setFixedLengthStreamingMode(body.size)
            device?.let { setRequestProperty("X-Device", it) }; sig?.let { setRequestProperty("X-Sig", it) }
            outputStream.use { it.write(body) }
            val code = responseCode
            Triple(code, String((if (code < 400) inputStream else errorStream)?.readBytes() ?: ByteArray(0)), getHeaderField("X-Sig"))
        }

    @Test fun oneSyncOverHttpTakesTheRequestAndAnswersWithTheEightKindsAndOurOwnState() {
        store.addPeer("Tab-aaaaaa", secret)
        val s = KumapieHub.newServer(ctx, store, 0, InetAddress.getLoopbackAddress()).also { it.start() }
        try {
            val body = request("Tab-aaaaaa", SyncProtocol.KUMAPIE, cards = true).toString().toByteArray()
            val r = post("/sync", body, "Tab-aaaaaa", PeerSync.sign(secret, body), s.localPort)
            assertEquals(r.second, 200, r.first)
            assertTrue(PeerSync.verify(secret, r.second.toByteArray(), r.third))
            val o = JSONObject(r.second)
            assertEquals(Progress.of(ctx).device, o.getString("device"))
            assertEquals("kumapie", o.getString("app"))
            val moved = o.getJSONArray("moved")
            assertEquals(8, moved.length())
            assertEquals("Cards backed up", moved.getJSONObject(0).getString("what")); assertEquals(1, moved.getJSONObject(0).getInt("add"))
            assertEquals("Review events", moved.getJSONObject(1).getString("what")); assertEquals(1, moved.getJSONObject(1).getInt("add"))
            assertTrue(o.getJSONObject("progress").has("Tab-aaaaaa")); assertTrue(o.getJSONObject("progress").has(Progress.of(ctx).device))
            assertTrue(o.getJSONObject("devices").has("Tab-aaaaaa"))
            assertFalse(o.has("cards"))
            assertTrue(File(ctx.filesDir, "devices/Tab-aaaaaa.json").readText().contains("\"cards\""))
            assertEquals("Galaxy Tab S7+", JSONObject(File(ctx.filesDir, "devices/labels.json").readText()).getString("Tab-aaaaaa"))
            assertEquals("Galaxy Tab S7+", o.getJSONObject("devices").getJSONObject("Tab-aaaaaa").optString("label"))
            assertTrue("the hub sends its own label at the top (clients read it there)", o.optString("label").isNotBlank())
            val again = post("/sync", body, "Tab-aaaaaa", PeerSync.sign(secret, body), s.localPort)
            assertEquals(0, JSONObject(again.second).getJSONArray("moved").getJSONObject(1).getInt("add"))
        } finally { s.stop() }
    }

    @Test fun cardsFromAnotherAppAreDroppedAndNeverBackedUp() {
        val o = KumapieHub.merge(ctx, store, request("kumahon Tab", SyncProtocol.KUMAHON, cards = true))
        assertEquals(0, o.getJSONArray("moved").getJSONObject(0).getInt("add"))
        assertFalse(File(ctx.filesDir, "devices/kumahon_Tab.json").readText().contains("\"cards\""))
        val old = KumapieHub.merge(ctx, store, request("Old-bbbbbb", null, cards = true))
        assertEquals(0, old.getJSONArray("moved").getJSONObject(0).getInt("add"))
    }

    @Test fun anotherPersonsFileIsA422WithTheTextAndChangesNothing() {
        store.addPeer("Tab-aaaaaa", secret)
        val s = KumapieHub.newServer(ctx, store, 0, InetAddress.getLoopbackAddress()).also { it.start() }
        try {
            val body = request("Tab-aaaaaa", "kumapie", false).put("person", "someone-else").toString().toByteArray()
            val r = post("/sync", body, "Tab-aaaaaa", PeerSync.sign(secret, body), s.localPort)
            assertEquals(422, r.first); assertTrue(r.second, r.second.contains("someone-else"))
            assertFalse(File(ctx.filesDir, "devices/Tab-aaaaaa.json").exists())
            assertEquals(403, post("/sync", body, "Tab-aaaaaa", "00", s.localPort).first)
            assertEquals(403, post("/sync", body, "Nobody", PeerSync.sign(secret, body), s.localPort).first)
        } finally { s.stop() }
    }

    @Test fun aPcSyncedDeviceIsNotAHubAndGetsA409() {
        Settings(ctx).prefs.edit().putString("server", "http://192.168.0.10:8769").commit()
        try {
            assertEquals(409, KumapieHub.gate(ctx, "/sync")?.status)
            assertEquals(409, KumapieHub.gate(ctx, "/pair")?.status)
        } finally { Settings(ctx).prefs.edit().remove("server").commit() }
        assertNull(KumapieHub.gate(ctx, "/sync"))
    }

    @Test fun thePairedSecretsOfTheUpgradeCarryOverOnceAndSurviveAnUnreadableStore() {
        val peers = JSONObject().put("Tab-aaaaaa", "a".repeat(64)).put("Chromecast-bbbbbb", "b".repeat(64)).put("Pixel-cccccc", "c".repeat(64)).toString()
        val file = File(ctx.filesDir, "hub/migrate.json")
        val fresh = HubStore(file, "me-hub", person = "me", app = "kumapie")
        assertEquals(3, KumapieHub.migrate(peers, fresh))
        assertEquals("b".repeat(64), fresh.secretOf("Chromecast-bbbbbb"))
        assertEquals(0, KumapieHub.migrate(peers, fresh))
        fresh.addPeer("Tab-aaaaaa", "d".repeat(64))
        assertEquals(0, KumapieHub.migrate(peers, fresh))
        assertEquals("a".repeat(64), fresh.secretOf("Tab-aaaaaa"))
        file.writeText("{ not json")
        val broken = HubStore(file, "me-hub", person = "me", app = "kumapie")
        assertNull(broken.secretOf("Pixel-cccccc"))
        assertEquals(3, KumapieHub.migrate(peers, broken))
        assertEquals("c".repeat(64), HubStore(file, "me-hub", person = "me", app = "kumapie").secretOf("Pixel-cccccc"))
        assertEquals(0, KumapieHub.migrate(null, broken)); assertEquals(0, KumapieHub.migrate("garbage", broken))
    }

    @Test fun anAllowedDeviceIsPairedInTheStoreAndInTheOldPrefsMap() {
        DeviceSync.allow(ctx, DeviceSync.Asking("Phone-dddddd", "e".repeat(64), "")).join()
        assertEquals("e".repeat(64), store.secretOf("Phone-dddddd"))
        assertTrue(Settings(ctx).prefs.getString("sync_peers", "").orEmpty().contains("Phone-dddddd"))
    }
}
