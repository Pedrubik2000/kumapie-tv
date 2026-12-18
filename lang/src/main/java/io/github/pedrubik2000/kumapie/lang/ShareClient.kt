package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class NotEnoughSpace : IOException("Not enough space")

object ShareClient {
    const val MIN_FREE = 2L shl 30
    private const val CHECK_EVERY = 16L shl 20

    class Dict(val folder: String, val title: String, val size: Long, val extra: JSONObject? = null)
    class Listing(val episodes: List<SavedEpisodes.Meta>, val dicts: List<Dict>, val label: String = "", val audio: JSONObject? = null, val follow: Boolean = false)

    fun list(address: String, me: String, secret: String, path: String = "/share/list", waitMs: Int = 0): Listing {
        val c = PeerSync.open(address, path, me, secret)
        if (waitMs > 0) { c.connectTimeout = waitMs; c.readTimeout = waitMs }
        try {
            if (c.responseCode != 200) throw IOException("share/list answered ${c.responseCode}")
            val o = JSONObject(c.inputStream.use { String(it.readBytes()) })
            val eps = o.optJSONArray("episodes")?.let { a -> (0 until a.length()).map { SavedEpisodes.Meta.of(a.getJSONObject(it)) } }.orEmpty()
            val dicts = o.optJSONArray("dicts")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { d -> Dict(d.getString("folder"), d.optString("title"), d.optLong("size"), d.optJSONObject("extra")) } } }.orEmpty()
            return Listing(eps, dicts, o.optString("label"), o.optJSONObject("audio"), o.optBoolean(DictFollow.FLAG))
        } finally { c.disconnect() }
    }

    fun fromPeer(address: String, me: String, secret: String, id: String, device: String = ""): (Long) -> HttpURLConnection =
        { from -> PeerSync.open(address, SharePick.filePath(id, device), me, secret, from = from) }

    fun fromUrl(link: String): (Long) -> HttpURLConnection = { from ->
        (URL(link).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 120_000
            if (from > 0) setRequestProperty("Range", "bytes=$from-")
        }
    }

    fun download(store: SavedEpisodes, meta: SavedEpisodes.Meta, open: (Long) -> HttpURLConnection, cancelled: () -> Boolean = { false },
                 minFree: Long = MIN_FREE, progress: (Long, Long) -> Unit = { _, _ -> }): SavedEpisodes.Meta? {
        val part = store.part(meta.id, meta.ext)
        val sizeFile = File(part.path + ".size")
        fun restart(): SavedEpisodes.Meta? { part.delete(); sizeFile.delete(); return download(store, meta, open, cancelled, minFree, progress) }
        var have = part.length()
        val expected = meta.size.takeIf { it > 0 } ?: sizeFile.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: -1L
        val c = open(have)
        try {
            val code = c.responseCode
            if (code == 416 && have > 0) {
                if (expected > 0 && have == expected) { sizeFile.delete(); return store.finish(meta.copy(size = have), part) }
                return restart()
            }
            if (code !in 200..299) throw IOException("answered $code")
            if (code != 206) have = 0
            if (have > 0) {
                val whole = c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
                if (expected > 0 && whole > 0 && whole != expected) return restart()
            }
            val total = c.contentLengthLong.let { if (it < 0) -1 else have + it }
            if (have == 0L && total > 0) sizeFile.apply { parentFile?.mkdirs() }.writeText(total.toString())
            if (total > 0 && store.freeBytes() - (total - have) < minFree) throw NotEnoughSpace()
            var checked = have
            FileOutputStream(part, have > 0).use { out ->
                c.inputStream.use { input ->
                    val buf = ByteArray(64 shl 10)
                    while (true) {
                        if (cancelled()) return null
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        have += n
                        progress(have, total)
                        if (have - checked >= CHECK_EVERY) { checked = have; if (store.freeBytes() < minFree) throw NotEnoughSpace() }
                    }
                }
            }
            if (total > 0 && have != total) throw IOException("stopped at $have of $total bytes")
            sizeFile.delete()
            return store.finish(meta.copy(size = have), part)
        } finally { c.disconnect() }
    }
}
