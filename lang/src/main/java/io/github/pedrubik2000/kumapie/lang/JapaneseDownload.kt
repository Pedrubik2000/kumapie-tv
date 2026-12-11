package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

const val USER_AGENT = "kumapie/1 (https://github.com/Pedrubik2000/kumapie-tv)"

fun fetchResumable(url: String, part: File, stopped: () -> Boolean = { false }, progress: (Long, Long) -> Unit = { _, _ -> }) {
    val have = if (part.exists()) part.length() else 0L
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15_000
    conn.readTimeout = 60_000
    conn.setRequestProperty("User-Agent", USER_AGENT)
    if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
    try {
        val code = conn.responseCode
        if (code == 416 && have > 0) return
        if (code != 200 && code != 206) throw IOException("HTTP $code")
        val append = code == 206
        val total = (if (append) have else 0L) + conn.contentLengthLong.coerceAtLeast(0)
        var done = if (append) have else 0L
        conn.inputStream.use { input ->
            FileOutputStream(part, append).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    if (stopped()) throw IOException("stopped")
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    progress(done, total)
                }
            }
        }
        if (total > 0 && done < total) throw IOException(tr("connection closed early"))
    } finally {
        conn.disconnect()
    }
}

object JapaneseDownload {
    private const val SPLITTER_CHECK_MS = 24 * 60 * 60 * 1000L

    fun run(dic: File, local: File, splitter: () -> JitenSplitter?, fetch: (String, File, Boolean) -> Unit, status: (String, Float) -> Unit) {
        val dir = dic.parentFile!!.apply { mkdirs() }
        if (!dic.exists()) sudachi(dic, fetch, status)
        splitterFromRelease(dir, fetch)
        resplitLocal(local, splitter, status)
    }

    private fun sudachi(dic: File, fetch: (String, File, Boolean) -> Unit, status: (String, Float) -> Unit) {
        val wheel = File(dic.parentFile, "sudachidict-core.whl.part")
        fetch(JapaneseModel.URL, wheel, false)
        if (sha256Of(wheel) != JapaneseModel.WHEEL_SHA256) {
            wheel.delete()
            throw IOException(tr("the download is damaged, trying again"))
        }
        status(tr("Unpacking…"), 0.95f)
        val tmp = File(dic.parentFile, "${dic.name}.tmp").apply { delete() }
        ZipInputStream(wheel.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "sudachidict_core/resources/system.dic") {
                    tmp.outputStream().use { zip.copyTo(it) }
                    break
                }
            }
        }
        if (tmp.length() < 10_000_000) throw IOException(tr("the download has no Sudachi dictionary"))
        if (!tmp.renameTo(dic)) throw IOException(tr("couldn't move the dictionary into place"))
        wheel.delete()
    }

    private fun splitterFromRelease(dir: File, fetch: (String, File, Boolean) -> Unit) {
        val files = JapaneseModel.SPLITTER_FILES.map { File(dir, it) }
        val stamp = File(dir, "jiten-splitter.version")
        val now = System.currentTimeMillis()
        if (stamp.exists() && files.all { it.exists() } && now - stamp.lastModified() in 0 until SPLITTER_CHECK_MS) return
        val json = File(dir, SplitterManifest.NAME + ".part").apply { delete() }
        val manifest = try {
            fetch(SplitterManifest.BASE + SplitterManifest.NAME, json, true)
            SplitterManifest.parse(json.readText())
        } catch (e: IOException) {
            if (!files.all { it.exists() }) throw e
            return
        } catch (e: JSONException) {
            if (!files.all { it.exists() }) throw IOException(tr("the download is damaged, trying again"))
            return
        } finally { json.delete() }
        if (stamp.exists() && stamp.readText() == manifest.version && files.all { it.exists() }) { stamp.writeText(manifest.version); return }
        val fetched = ArrayList<Pair<File, File>>()
        for (entry in manifest.files) {
            val f = File(dir, entry.name)
            if (f.exists() && entry.matches(f)) continue
            val part = File(f.path + "." + entry.sha256.take(12) + ".part")
            if (part.length() > entry.size) part.delete()
            fetch(SplitterManifest.BASE + entry.name, part, false)
            if (!entry.matches(part)) {
                part.delete()
                throw IOException(tr("the download is damaged, trying again"))
            }
            fetched += part to f
        }
        for ((part, f) in fetched) {
            f.delete()
            if (!part.renameTo(f)) throw IOException(tr("couldn't move the dictionary into place"))
        }
        stamp.writeText(manifest.version)
        val keep = manifest.files.map { "${it.name}.${it.sha256.take(12)}.part" }.toSet()
        dir.listFiles { f -> f.name.endsWith(".part") && f.name !in keep && files.any { f.name.startsWith(it.name) } }?.forEach { it.delete() }
    }

    private fun resplitLocal(local: File, splitter: () -> JitenSplitter?, status: (String, Float) -> Unit) {
        val s = splitter() ?: return
        val files = local.listFiles().orEmpty().map { File(it, "episode.json") }.filter { it.exists() }
        for ((i, f) in files.withIndex()) {
            val json = runCatching { JSONObject(f.readText()) }.getOrNull() ?: continue
            if (json.optString("lang") != "ja" || json.optString("splitter") == JitenSplitter.ID) continue
            status(tr("Splitting episodes again: %1\$d of %2\$d", i + 1, files.size), 0.99f)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(resplitEpisode(json, s).toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }
}
