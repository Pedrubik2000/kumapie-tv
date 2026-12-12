package io.github.pedrubik2000.kumapie.mobile.sync

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.KumapieHub
import io.github.pedrubik2000.kumapie.lang.hubTakesCards
import kumahub.srs.CardWire
import kumahub.srs.PeerSync
import kumahub.srs.Srs
import kumahub.srs.SyncProtocol
import kumahub.srs.cardByKey
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KumapieHubCardsTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val secret = "5a".repeat(32)

    @Test fun cardsGoOnlyToAHubThatTakesThem() {
        File(ctx.filesDir, "hub").deleteRecursively()
        val store = KumapieHub.store(ctx).also { it.addPeer("PC-bbbbbb", secret) }
        val old = kumahub.srs.hub.HubServer(store, 0, InetAddress.getLoopbackAddress()).also { it.start() }
        try { assertFalse(hubTakesCards("127.0.0.1:${old.localPort}", "PC-bbbbbb", secret)) } finally { old.stop() }
        val now = KumapieHub.newServer(ctx, store, 0, InetAddress.getLoopbackAddress()).also { it.start() }
        try {
            assertTrue(hubTakesCards("127.0.0.1:${now.localPort}", "PC-bbbbbb", secret))
            assertFalse(hubTakesCards("127.0.0.1:${now.localPort}", "PC-cccccc", secret))
        } finally { now.stop() }
    }

    @Test fun aCardSentToTheHubLandsInItsOwnStoreAndIsConfirmed() {
        File(ctx.filesDir, "hub").deleteRecursively()
        val store = KumapieHub.store(ctx).also { it.addPeer("PC-bbbbbb", secret) }
        val card = Srs.Card(0, 0, 0, "猫[ねこ]", "猫がいる", "cat", "{}", "", null, null, null, 1_700_000_000_000L, 1_700_000_000_000L, null, null, null, null)
        val wire = CardWire.json(CardWire.of(card)!!)
        val body = JSONObject().put("format", "kumapie-device-1").put("device", "PC-bbbbbb").put("person", io.github.pedrubik2000.kumapie.lang.SrsCards.LOCAL)
            .put("app", SyncProtocol.KUMAPIE).put("made", System.currentTimeMillis()).put("events", JSONArray())
            .put("cards", JSONObject().put("since", 0).put("db", "").put("up", JSONArray().put(wire))).toString().toByteArray()
        val s = KumapieHub.newServer(ctx, store, 0, InetAddress.getLoopbackAddress()).also { it.start() }
        try {
            val c = (URL("http://127.0.0.1:${s.localPort}/sync").openConnection() as HttpURLConnection).run {
                requestMethod = "POST"; doOutput = true; setFixedLengthStreamingMode(body.size)
                setRequestProperty("X-Device", "PC-bbbbbb"); setRequestProperty("X-Sig", PeerSync.sign(secret, body))
                outputStream.use { it.write(body) }
                assertEquals(200, responseCode)
                JSONObject(String(inputStream.readBytes()))
            }
            assertEquals(wire.getString("key"), c.getJSONObject("cards").getJSONArray("ok").getString(0))
            assertNotNull(Cards.get(ctx).srs.own(Lang.JAPANESE).srs.cardByKey(wire.getString("key"), "猫[ねこ]"))
        } finally { s.stop() }
    }
}
