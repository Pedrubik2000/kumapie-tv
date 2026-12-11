package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.lang.DeleteWatched
import io.github.pedrubik2000.kumapie.lang.NotEnoughSpace
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.lang.SharePick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kumahub.srs.PeerSync
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

object PcShare {
    private const val LIST_WAIT_MS = 2_500L
    private const val COPY_RETRIES = 5
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val one = Mutex()
    private val stop = ConcurrentHashMap.newKeySet<String>()
    val store by lazy { SavedEpisodes.of(Japanese.context) }
    val copying = mutableStateMapOf<String, Float>()
    var said by mutableStateOf("")
    private var listedOnce: Map<String, SavedEpisodes.Meta>? = null

    class Peer(val address: String, val me: String, val secret: String)

    fun peer(): Peer? {
        val p = PcSync.peer
        val secret = PcSync.prefsForHub.get(PeerSync.SECRET)
        return if (p.paired() && !secret.isNullOrBlank()) Peer(p.hub(), p.deviceName(), secret) else null
    }

    fun peerName() = PcSync.prefsForHub.get(PeerSync.NAME) ?: "Main kumapie"

    suspend fun listed(fresh: Boolean = true): Map<String, SavedEpisodes.Meta> {
        if (!fresh) listedOnce?.let { return it }
        val p = peer() ?: return emptyMap()
        val ask = scope.async { runCatching { ShareClient.list(p.address, p.me, p.secret).episodes.associateBy { it.id } }.getOrNull() }
        return (withTimeoutOrNull(LIST_WAIT_MS) { ask.await() } ?: emptyMap()).also { listedOnce = it }
    }

    fun here(): Set<String> = store.list().map { it.id }.toSet()

    private val proxy by lazy {
        val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
        thread(isDaemon = true, name = "share-proxy") { while (true) server.accept().let { s -> thread(isDaemon = true) { runCatching { pass(s) } } } }
        server.localPort
    }

    private fun pass(s: Socket) = s.use {
        val head = s.getInputStream().bufferedReader(Charsets.ISO_8859_1).let { r -> generateSequence { r.readLine()?.takeIf { l -> l.isNotEmpty() } }.toList() }
        val path = head.firstOrNull()?.split(' ')?.getOrNull(1)?.takeIf { it.startsWith("/share/file?") } ?: return
        val from = head.firstOrNull { it.startsWith("Range:", true) }?.substringAfter("bytes=")?.substringBefore('-')?.trim()?.toLongOrNull() ?: 0L
        val p = peer() ?: return
        val c = PeerSync.open(p.address, path, p.me, p.secret, from = from)
        try {
            val out = s.getOutputStream()
            val keep = listOf("Content-Length", "Content-Range", "Content-Type").mapNotNull { h -> c.getHeaderField(h)?.let { "$h: $it\r\n" } }.joinToString("")
            out.write("HTTP/1.1 ${c.responseCode} OK\r\nAccept-Ranges: bytes\r\n${keep}Connection: close\r\n\r\n".toByteArray())
            if (c.responseCode in 200..299) c.inputStream.use { it.copyTo(out) }
            out.flush()
        } finally { c.disconnect() }
    }

    fun peerUrl(id: String) = "http://127.0.0.1:$proxy${SharePick.filePath(id)}"

    fun base(title: Found, id: String, name: String) =
        mapOf("lang" to "ja", "type" to title.type, "id" to id, "title" to name, "show" to title.name, "file" to "")

    suspend fun pick(title: Found, id: String, name: String): Map<String, String>? {
        store.file(id)?.let { return base(title, id, name) + ("url" to it.toURI().toString()) }
        return if (id in listed(fresh = false)) base(title, id, name) + ("url" to peerUrl(id)) else null
    }

    fun ours(url: String?) = url != null && (url.startsWith("file:") || "/share/file?" in url)

    fun copy(meta: SavedEpisodes.Meta, url: String? = null) = synchronized(copying) {
        if (meta.id in copying || store.get(meta.id) != null) return@synchronized
        copying[meta.id] = 0f
        scope.launch { one.withLock { run(meta.copy(savedAt = System.currentTimeMillis()), url) } }
    }

    fun cancel(id: String) { stop += id }

    private fun run(meta: SavedEpisodes.Meta, url: String?) {
        try {
            repeat(COPY_RETRIES) {
                if (meta.id in stop) return
                val open = url?.let(ShareClient::fromUrl) ?: peer()?.let { ShareClient.fromPeer(it.address, it.me, it.secret, meta.id) } ?: return
                try {
                    ShareClient.download(store, meta, open, { meta.id in stop }) { have, total -> if (total > 0) copying[meta.id] = have.toFloat() / total }
                    return
                } catch (e: NotEnoughSpace) { throw e } catch (_: IOException) { Thread.sleep(2_000L shl it) }
            }
            said = "Couldn't copy ${meta.show} ${meta.number}"
        } catch (_: NotEnoughSpace) {
            said = "Not enough space"
            stop += copying.keys
        } finally { copying.remove(meta.id); stop.remove(meta.id) }
    }

    fun series(d: Discovery, title: Found, from: String?) { scope.launch {
        val page = TitlePage(d, title)
        page.load()
        val eps = page.episodes
        val peer = listed(fresh = false)
        var queued = 0
        SharePick.series(eps.map { it.getString("id") }, from ?: page.next?.optString("id"), here()).forEach { id ->
            val n = eps.firstOrNull { it.getString("id") == id }?.optInt("number") ?: 0
            peer[id]?.let { copy(it); queued++; return@forEach }
            val q = runCatching { page.best(id, pickName(title.name, n)) }.getOrNull() ?: return@forEach
            val url = q["url"]?.takeIf { it.startsWith("http") } ?: return@forEach
            copy(SavedEpisodes.Meta(id, title.id, title.name, n, 0, 0, SavedEpisodes.safeExt(q["file"].orEmpty().substringAfterLast('.', "mkv"))), url)
            queued++
        }
        said = if (queued == 0) "Nothing to download" else "Downloading $queued episodes"
    } }

    fun deleteWatched(settings: Settings, open: String? = null) {
        if (!settings.prefs.getBoolean(DeleteWatched.KEY, true)) return
        scope.launch { runCatching { DeleteWatched.run(store, settings.prefs.getString(SeenMarks.KEY, null), System.currentTimeMillis(), setOfNotNull(open)) } }
    }
}

@androidx.compose.runtime.Composable
internal fun SharedRow(meta: SavedEpisodes.Meta, onPlay: () -> Unit) {
    val at = PcShare.copying[meta.id]
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 6.dp)) {
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            Button("Play", icon = "▶", onClick = onPlay)
            if (at == null) Button("Copy", icon = "↓") { PcShare.copy(meta) } else Button("Cancel") { PcShare.cancel(meta.id) }
        }
        at?.let { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = 4.dp).fillMaxWidth(it).height(2.dp).background(Look.accent)) }
    }
}
