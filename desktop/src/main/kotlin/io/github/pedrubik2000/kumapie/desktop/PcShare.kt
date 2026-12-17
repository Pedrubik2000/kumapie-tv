package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.lang.CopyQueue
import io.github.pedrubik2000.kumapie.lang.EpisodeSource
import org.json.JSONObject
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.SeriesDownload
import io.github.pedrubik2000.kumapie.lang.ShareClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors

object PcShare {
    private const val SPACE_CHECK_MS = 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = CopyQueue()
    private const val ROOT = "desktop_saved_root"
    private val prefs = android.content.Context().getSharedPreferences("kumapie", 0)
    private val defaultRoot get() = Japanese.context.getExternalFilesDir(null) ?: Japanese.context.filesDir
    var root by mutableStateOf(prefs.getString(ROOT, null)?.let(::File) ?: defaultRoot)
        private set
    val store = SavedEpisodes { root }

    suspend fun useFolder(picked: File): String? = withContext(Dispatchers.IO) {
        if (queue.busy()) return@withContext tr("Episodes are still copying. Change the folder when they finish.")
        val f = if (picked.name.equals("saved", ignoreCase = true)) picked.parentFile ?: picked else picked
        val target = File(f, "saved").apply { mkdirs() }
        if (!runCatching { File.createTempFile("kumapie", null, target).delete() }.getOrDefault(false)) return@withContext tr("kumapie can't write in that folder. Choose another one.")
        val old = store.dir
        prefs.edit().putString(ROOT, f.path).apply()
        withContext(Dispatchers.Main) { root = f }
        moveSaved(old, target)
        null
    }
    var said by mutableStateOf("")
    private const val KEEP_MS = 60_000L
    @Volatile private var last: Pair<Long, Map<String, SavedEpisodes.Meta>>? = null

    suspend fun peers(fresh: Boolean): Map<String, SavedEpisodes.Meta> {
        if (!fresh) last?.takeIf { System.currentTimeMillis() - it.first < KEEP_MS }?.let { return it.second }
        val relay = PcHub.relay ?: return emptyMap()
        return withContext(Dispatchers.IO) { relay.others(null).associateBy { it.id } }.also { last = System.currentTimeMillis() to it }
    }

    private const val STREAMS = 4
    private val token = kumahub.srs.PeerSync.newSecret()

    private val proxy by lazy {
        System.setProperty("sun.net.httpserver.maxReqTime", "10")
        HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
            executor = Executors.newFixedThreadPool(STREAMS) { r -> Thread(r).apply { isDaemon = true } }
            createContext("/share/file") { x -> try { relayTo(x) } finally { x.close() } }
            start()
        }
    }

    private fun relayTo(x: HttpExchange) {
        val q = x.requestURI.rawQuery.orEmpty().split('&').associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
        val known = x.requestHeaders.getFirst("Host") == "127.0.0.1:${x.localAddress.port}" &&
            java.security.MessageDigest.isEqual(q["t"].orEmpty().toByteArray(), token.toByteArray())
        if (!known) return x.sendResponseHeaders(403, -1)
        val up = runCatching { PcHub.relay?.open(q["from"].orEmpty(), q["id"].orEmpty(), x.requestHeaders.getFirst("Range")) }.getOrNull()
            ?: return x.sendResponseHeaders(502, -1)
        up.input.use { input ->
            up.contentRange?.let { x.responseHeaders.add("Content-Range", it) }
            x.responseHeaders.add("Accept-Ranges", "bytes")
            val ok = up.status in 200..299
            x.sendResponseHeaders(up.status, if (!ok) -1 else up.length.coerceAtLeast(0))
            if (ok) runCatching { input.copyTo(x.responseBody) }
        }
    }

    private fun peerUrl(id: String): String? = last?.second?.get(id)?.let { m ->
        "http://127.0.0.1:${proxy.address.port}/share/file?id=${URLEncoder.encode(id, "UTF-8")}&from=${URLEncoder.encode(m.device, "UTF-8")}&t=$token"
    }

    fun source(addons: Discovery, settings: Settings) = EpisodeSource(store, object : EpisodeSource.Peer {
        override suspend fun listed(fresh: Boolean) = peers(fresh)
        override fun fileUrl(id: String) = peerUrl(id)
    }, settings.prefs::fileUsed, { f, id, name -> TitlePage(addons, f).run { loadKept(); best(id, name, ::seededPick) } })

    fun prepareSubs() { scope.launch(Dispatchers.IO) {
        io.github.pedrubik2000.kumapie.lang.SubsAhead.run(prefs, store, prefs.getString("jimaku_key", "").orEmpty(),
            prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true), { io.github.pedrubik2000.kumapie.data.Playing.on }) { true }
    } }

    fun redoSubs(show: String, except: String?) {
        io.github.pedrubik2000.kumapie.lang.SubsAhead.redo(prefs, store.list(), show, except, prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true))
        prepareSubs()
    }

    private fun copy(meta: SavedEpisodes.Meta, url: String) {
        val turn = queue.add(meta.id) ?: return
        scope.launch { queue.inTurn(turn) { try { run(meta, url) } finally { queue.drop(meta.id) } } }
    }

    private suspend fun run(meta: SavedEpisodes.Meta, url: String) {
        var fails = 0
        while (true) when (val end = CopyQueue.attempt(fails) { ShareClient.download(store, meta, ShareClient.fromUrl(url)) }) {
            CopyQueue.Done -> { prepareSubs(); return }
            CopyQueue.NoSpace -> { said = tr("Not enough space: copies wait for free space"); CopyQueue.waitForSpace(store, SPACE_CHECK_MS); said = "" }
            else -> { delay(2_000L shl fails++); if (end == CopyQueue.Failed) { said = tr("Couldn't copy %1\$s %2\$s", meta.show, meta.number); return } }
        }
    }

    fun series(d: Discovery, title: Found, from: String?) { scope.launch {
        val page = TitlePage(d, title)
        page.load()
        val items = SeriesDownload.plan(page.episodes, from ?: page.next?.optString("id"), store.list().map { it.id }.toSet(), emptyMap())
        val count = SeriesDownload.queue(title, items, { id, n -> page.best(id, pickName(title.name, n), ::seededPick) }) { m, url -> url?.let { copy(m, it) } }
        said = if (count == 0) tr("Nothing to download") else tr("Downloading %d episodes", count)
    } }
}

internal fun moveSaved(old: File, target: File) {
    if (old.canonicalPath == target.canonicalPath) return
    File(target.parentFile, "saved-moving").deleteRecursively()
    val inside = target.canonicalPath + File.separator
    old.listFiles().orEmpty().filter { File(it, "meta.json").isFile && !inside.startsWith(it.canonicalPath + File.separator) }.forEach { d ->
        val to = File(target, d.name)
        if (to.exists()) return@forEach
        runCatching { java.nio.file.Files.move(d.toPath(), to.toPath()) }.onFailure {
            val temp = File(target.parentFile, "saved-moving/" + d.name)
            runCatching { d.copyRecursively(temp, overwrite = true); check(temp.renameTo(to)); d.deleteRecursively() }.onFailure { temp.deleteRecursively() }
        }
    }
}

internal fun seededPick(files: List<JSONObject>): JSONObject? =
    files.firstOrNull { !it.optBoolean("torrent") } ?: files.maxByOrNull { it.optInt("seeders") }
