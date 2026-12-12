package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Lang
import kumahub.srs.CardClient
import kumahub.srs.FilePeerPrefs
import org.json.JSONObject
import java.io.File

internal class CardSide(private val context: Context, private val hub: String) {
    private val store by lazy { Cards.get(context).srs.own(Lang.JAPANESE).srs }
    private val client = CardClient(FilePeerPrefs(File(context.filesDir, "sync/cards.properties")), { CardMedia.dir(context) },
        { runCatching { Log.i("kumapie", it) } }, today = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK))
    private var sent = emptyMap<String, Pair<Long, Long>>()
    var more = false
        private set

    fun put(pay: JSONObject) {
        val (part, s) = client.request(store, hub)
        sent = s
        pay.put("cards", part)
    }

    fun take(answer: JSONObject) {
        more = answer.optJSONObject("cards")?.let { client.take(store, it, sent, hub) } == true
    }

    fun move(address: String, device: String, secret: String) = client.move(address, device, secret)
}

fun hubTakesCards(address: String, device: String, secret: String): Boolean = runCatching {
    kumahub.srs.PeerSync.open(address, "/media/put", device, secret, ByteArray(0)).run { try { responseCode == 400 } finally { disconnect() } }
}.getOrDefault(false)
