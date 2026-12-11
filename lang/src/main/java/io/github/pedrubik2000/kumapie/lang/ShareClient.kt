package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import org.json.JSONObject
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class NotEnoughSpace : IOException("Not enough space")

object ShareClient {
    const val MIN_FREE = 2L shl 30
    private const val CHECK_EVERY = 16L shl 20

    class Dict(val folder: String, val title: String, val size: Long)
    class Listing(val episodes: List<SavedEpisodes.Meta>, val dicts: List<Dict>)

    fun list(address: String, me: String, secret: String): Listing {
        val c = PeerSync.open(address, "/share/list", me, secret)
        try {
            if (c.responseCode != 200) throw IOException("share/list answered ${c.responseCode}")
            val o = JSONObject(c.inputStream.use { String(it.readBytes()) })
            val eps = o.optJSONArray("episodes")?.let { a -> (0 until a.length()).map { SavedEpisodes.Meta.of(a.getJSONObject(it)) } }.orEmpty()
            val dicts = o.optJSONArray("dicts")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { d -> Dict(d.getString("folder"), d.optString("title"), d.optLong("size")) } } }.orEmpty()
            return Listing(eps, dicts)
        } finally { c.disconnect() }
    }

    fun fromPeer(address: String, me: String, secret: String, id: String): (Long) -> HttpURLConnection =
        { from -> PeerSync.open(address, "/share/file?id=${URLEncoder.encode(id, "UTF-8")}", me, secret, from = from) }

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
        var have = part.length()
        val c = open(have)
        try {
            val code = c.responseCode
            if (code == 416 && have > 0) return store.finish(meta.copy(size = have), part)
            if (code !in 200..299) throw IOException("answered $code")
            if (code != 206) have = 0
            val total = c.contentLengthLong.let { if (it < 0) -1 else have + it }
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
            return store.finish(meta.copy(size = have), part)
        } finally { c.disconnect() }
    }
}
