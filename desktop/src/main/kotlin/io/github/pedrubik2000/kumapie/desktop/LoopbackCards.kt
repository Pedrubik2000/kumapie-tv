package io.github.pedrubik2000.kumapie.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.lang.CardApi
import io.github.pedrubik2000.kumapie.lang.LocalToken
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress

object LoopbackCards {
    const val PORT = 8773
    private const val MAX_BODY = 8 shl 20
    private val api by lazy { CardApi(Store.own, { Store.mediaDir }, log = { android.util.Log.i("kumapie", it) }) }
    private val token by lazy { LocalToken.read(File(android.content.Context.dataDir, "local-token")) { android.util.Log.w("kumapie", it) } }
    private val pool by lazy { java.util.concurrent.Executors.newFixedThreadPool(3) { r -> Thread(r, "loopback-cards").apply { isDaemon = true } } }

    fun start() {
        System.setProperty("sun.net.httpserver.maxReqTime", "20")
        runCatching { token; open("127.0.0.1") }.onFailure { android.util.Log.w("kumapie", "loopback cards: port $PORT not opened: $it") }
            .onSuccess { runCatching { open("::1") }.onFailure { android.util.Log.i("kumapie", "loopback cards: IPv4 only: $it") } }
    }

    private fun open(host: String) = HttpServer.create(InetSocketAddress(InetAddress.getByName(host), PORT), 0).apply {
        createContext("/") { x -> try { answer(x) } finally { x.close() } }
        executor = pool
        start()
    }

    private fun pull(x: HttpExchange) {
        val r = if (!LocalToken.ok(token, x.requestHeaders.getFirst("X-Kumapie-Token"))) kumahub.srs.hub.HubServer.Reply(401, "token".toByteArray())
        else runCatching {
            val body = x.requestBody.use { it.readNBytes(kumahub.setup.SetupCopy.MAX_ANSWER + 1) }
            require(x.requestMethod == "POST" && body.size <= kumahub.setup.SetupCopy.MAX_ANSWER) { "POST, at most 1 MB" }
            val data = android.content.Context.dataDir
            io.github.pedrubik2000.kumapie.lang.SettingsPull.answer(io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs, File(data, "sync/settings.json"),
                File(data, "sync/sibling-pulled.txt"), PcSync.peer.deviceName(), x.requestHeaders.getFirst("X-Device").orEmpty(), x.requestHeaders.getFirst("X-Sig"), body)
        }.getOrElse { kumahub.srs.hub.HubServer.Reply(400, (it.message ?: it.toString()).toByteArray()) }
        r.sig?.let { x.responseHeaders.add("X-Sig", it) }
        x.sendResponseHeaders(r.status, if (r.body.isEmpty()) -1 else r.body.size.toLong())
        if (r.body.isNotEmpty()) x.responseBody.use { it.write(r.body) }
    }

    private fun media(x: HttpExchange) {
        val name = x.requestURI.query?.split('&')?.firstOrNull { it.startsWith("name=") }?.let { java.net.URLDecoder.decode(it.removePrefix("name="), "UTF-8") }
        if (!LocalToken.ok(token, x.requestHeaders.getFirst("X-Kumapie-Token"))) return x.sendResponseHeaders(401, -1)
        val file = name?.takeIf { x.requestMethod == "GET" }?.let(api::mediaFile) ?: return x.sendResponseHeaders(404, -1)
        x.responseHeaders.add("Content-Type", java.net.URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream")
        x.sendResponseHeaders(200, file.length())
        x.responseBody.use { o -> file.inputStream().use { it.copyTo(o) } }
    }

    private fun answer(x: HttpExchange) {
        if (x.requestURI.path == "/settings-pull") return pull(x)
        if (x.requestURI.path == "/media") return media(x)
        val (status, body) = runCatching { route(x) }.getOrElse { e ->
            when (e) {
                is IllegalArgumentException, is org.json.JSONException -> 400
                is IllegalStateException -> 409
                else -> 500
            } to JSONObject().put("error", e.message ?: e.toString())
        }
        val bytes = body.toString().toByteArray()
        x.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        x.sendResponseHeaders(status, bytes.size.toLong())
        x.responseBody.use { it.write(bytes) }
    }

    private fun route(x: HttpExchange): Pair<Int, JSONObject> {
        if (!LocalToken.ok(token, x.requestHeaders.getFirst("X-Kumapie-Token"))) return 401 to JSONObject().put("error", "token")
        val path = x.requestURI.path
        if (x.requestMethod == "GET" && path == "/version")
            return 200 to JSONObject().put("app", "kumapie").put("version", System.getProperty("jpackage.app-version") ?: "dev").put("api", 1).put("dictRemove", true)
        if (x.requestMethod == "GET" && path == "/hub")
            return 200 to PcHub.main().let { JSONObject().put("hub", it?.first ?: JSONObject.NULL).put("hubName", it?.second ?: JSONObject.NULL).put("hubApp", it?.let { PcHub.mainApp() } ?: JSONObject.NULL) }
        if (x.requestMethod == "GET" && path == "/anki-preset")
            return 200 to JSONObject().put("deck", CardsTo.deck).put("model", CardsTo.model).put("fields", JSONObject(CardsTo.preset)).put("anki", CardsTo.anki)
        if (x.requestMethod != "POST") return 405 to JSONObject().put("error", "POST")
        val raw = x.requestBody.use { it.readNBytes(MAX_BODY + 1) }
        require(raw.size <= MAX_BODY) { "body over 8 MB" }
        val o = if (raw.isEmpty()) JSONObject() else runCatching { JSONObject(String(raw)) }.getOrElse { throw IllegalArgumentException("body: JSON object") }
        return when (path) {
            "/sibling" -> PcHub.sibling(o.getString("secret")).let { (hub, name) -> 200 to JSONObject().put("hub", hub).put("name", name).put("hubApp", PcHub.mainApp()).put("hubName", PcHub.main()?.second ?: JSONObject.NULL) }
            "/queue" -> 200 to JSONObject().put("cards", api.queue(o.optLong("now", System.currentTimeMillis())))
            "/answer" -> {
                val c = api.find(o.getString("key"), o.optString("word").ifEmpty { null }) ?: return 404 to JSONObject().put("error", "no card")
                api.rate(c, o.optInt("rating"), o.optLong("id"), o.optLong("timeMs", System.currentTimeMillis()), o.optString("device"))
                200 to JSONObject().put("ok", true)
            }
            "/undo" -> 200 to JSONObject().put("card", api.undo(o.optString("device")) ?: return 409 to JSONObject().put("error", "nothing to undo"))
            "/mine" -> {
                val card = o.getJSONObject("card")
                if (CardsTo.anki) {
                    val w = requireNotNull(kumahub.srs.CardWire.read(card)) { "card: CardWire JSON whose key matches its word" }
                    val tmp = java.nio.file.Files.createTempDirectory("kumapie-mine").toFile()
                    try {
                        val media = CardApi(Store.own, { tmp }).media(o.optJSONArray("media"))
                        synchronized(Store.srs.mineLock) { CardsTo.send(CardsTo.fields(w), w.tags, tmp) }
                        200 to JSONObject().put("key", w.key).put("word", w.word).put("media", media)
                    } finally { tmp.deleteRecursively() }
                } else {
                    val media = api.media(o.optJSONArray("media"))
                    val w = api.put(card)
                    200 to JSONObject().put("key", w.key).put("word", w.word).put("media", media)
                }
            }
            "/delete" -> {
                check(!CardsTo.anki) { "cards go to Anki" }
                val c = api.delete(o.getString("key"), o.optString("word").ifEmpty { null }) ?: return 404 to JSONObject().put("error", "no card")
                CardRemoval.done(listOf(c.word))
                200 to JSONObject().put("key", o.getString("key")).put("word", c.word)
            }
            "/dict-remove" -> {
                val title = o.getString("title")
                val prefs = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs
                val here = PcDicts.yomitan.everything.firstOrNull { it.title == title && it.owner.isEmpty() }
                if (here != null) io.github.pedrubik2000.kumapie.lang.DictFollow.removeEverywhere(PcDicts.yomitan, here.folder)
                else io.github.pedrubik2000.kumapie.lang.DictFollow.mark(prefs, title)
                200 to JSONObject().put("title", title).put("id", io.github.pedrubik2000.kumapie.lang.DictFollow.id(title)).put("deleted", here != null)
            }
            "/state" -> 200 to api.state(o.getString("word"), o.optString("reading"))
            "/addContext" -> 200 to JSONObject().put("added", api.addContext(o.getString("key"), o.optString("word").ifEmpty { null }, o.getJSONObject("context")))
            "/import" -> 200 to api.import(o)
            "/anki" -> 200 to when {
                CardsTo.anki -> JSONObject().put("result", JSONObject.NULL).put("error", "cards go to Anki")
                else -> Hd.plain.answer(o)
            }
            "/colours" -> 200 to JSONObject().put("rows", WordColours.rows(o.getString("text")))
            else -> 404 to JSONObject().put("error", "no route $path")
        }
    }
}
