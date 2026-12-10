package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Log
import androidx.work.WorkerParameters
import io.github.pedrubik2000.kumapie.i18n.tr
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import org.json.JSONObject

private const val SPLITTER_CHECK_MS = 24 * 60 * 60 * 1000L

class JapaneseModelWorker(context: Context, params: WorkerParameters) : AssetWorker(context, params) {
    private val model = JapaneseModel(context)
    override val what = tr("the Japanese dictionary")
    override val notificationId = 994
    override val showAtStart = false

    override suspend fun run() {
        if (!model.isReady) sudachi()
        splitterFiles()
        resplitLocal()
    }

    private suspend fun splitterFiles() {
        val server = io.github.pedrubik2000.kumapie.data.Settings(applicationContext).server
        if (server.isNotEmpty()) {
            try { splitterFromPc(server) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Log.w("kumapie", "PC splitter files: $e") }
            if (model.splitterFiles.all { it.exists() }) return
        }
        splitterFromRelease()
    }

    private suspend fun splitterFromPc(server: String) {
        for (f in model.splitterFiles) {
            if (f.exists()) continue
            val part = File(f.path + ".part")
            fetch("$server/api/models/${f.name}", part)
            if (!part.renameTo(f)) throw IOException(tr("couldn't move the dictionary into place"))
        }
    }

    private suspend fun splitterFromRelease() {
        val dir = model.dic.parentFile!!
        val stamp = File(dir, "jiten-splitter.version")
        val now = System.currentTimeMillis()
        if (stamp.exists() && model.splitterFiles.all { it.exists() } && now - stamp.lastModified() in 0 until SPLITTER_CHECK_MS) return
        val json = File(dir, SplitterManifest.NAME + ".part").apply { delete() }
        val manifest = try {
            fetch(SplitterManifest.BASE + SplitterManifest.NAME, json, quiet = true)
            SplitterManifest.parse(json.readText())
        } catch (e: IOException) {
            keepFilesOr(e)
            return
        } catch (e: org.json.JSONException) {
            keepFilesOr(IOException(tr("the download is damaged, trying again")))
            return
        } finally { json.delete() }
        if (stamp.exists() && stamp.readText() == manifest.version && model.splitterFiles.all { it.exists() }) { stamp.writeText(manifest.version); return }
        val fetched = ArrayList<Pair<File, File>>()
        for (entry in manifest.files) {
            val f = File(dir, entry.name)
            if (f.exists() && entry.matches(f)) continue
            val part = File(f.path + "." + entry.sha256.take(12) + ".part")
            if (part.length() > entry.size) part.delete()
            fetch(SplitterManifest.BASE + entry.name, part)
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
        dir.listFiles { f -> f.name.endsWith(".part") && f.name !in keep && model.splitterFiles.any { f.name.startsWith(it.name) } }?.forEach { it.delete() }
    }

    private fun keepFilesOr(e: IOException) {
        if (!model.splitterFiles.all { it.exists() }) throw e
    }

    private suspend fun resplitLocal() {
        val splitter = model.splitter() ?: return
        val local = File(applicationContext.getExternalFilesDir(null) ?: applicationContext.filesDir, "local")
        val files = local.listFiles().orEmpty().map { File(it, "episode.json") }.filter { it.exists() }
        for ((i, f) in files.withIndex()) {
            val json = runCatching { JSONObject(f.readText()) }.getOrNull() ?: continue
            if (json.optString("lang") != "ja" || json.optString("splitter") == JitenSplitter.ID) continue
            report(tr("Splitting episodes again: %1\$d of %2\$d", i + 1, files.size), 0.99f)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(resplitEpisode(json, splitter).toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private suspend fun sudachi() {
        val base = model.dic.parentFile!!.apply { mkdirs() }
        val wheel = File(base, "sudachidict-core.whl.part")
        fetch(JapaneseModel.URL, wheel)
        report(tr("Unpacking…"), 0.95f)
        val tmp = File(base, "${model.dic.name}.tmp").apply { delete() }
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
        if (!tmp.renameTo(model.dic)) throw IOException(tr("couldn't move the dictionary into place"))
        wheel.delete()
    }
}
