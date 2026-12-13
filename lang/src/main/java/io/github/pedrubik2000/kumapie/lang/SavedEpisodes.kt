package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.SeenMarks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class SavedEpisodes(private val root: () -> File) {
    constructor(files: File) : this({ files })
    val dir: File get() = File(root(), "saved")

    data class Meta(val id: String, val titleId: String, val show: String, val number: Int, val size: Long, val savedAt: Long, val ext: String, val device: String = "", val label: String = "") {
        fun json(): JSONObject = JSONObject().put("id", id).put("titleId", titleId).put("show", show).put("number", number).put("size", size).put("savedAt", savedAt).put("ext", ext)
            .apply { if (device.isNotEmpty()) put("device", device).put("label", label) }

        companion object {
            fun of(o: JSONObject) = Meta(o.getString("id"), o.optString("titleId"), o.optString("show"), o.optInt("number"), o.optLong("size"), o.optLong("savedAt"), safeExt(o.optString("ext")),
                o.optString("device"), o.optString("label"))
        }
    }

    fun folder(id: String) = File(dir, safe(id))

    fun part(id: String, ext: String) = File(folder(id).apply { mkdirs() }, "video.${safeExt(ext)}.part")

    fun file(id: String): File? = get(id)?.let { File(folder(id), "video.${it.ext}") }

    @Synchronized fun finish(given: Meta, part: File): Meta {
        val meta = given.copy(ext = safeExt(given.ext), device = "", label = "")
        val f = part.parentFile
        val video = File(f, "video.${meta.ext}")
        Files.move(part.toPath(), video.toPath(), StandardCopyOption.REPLACE_EXISTING)
        val tmp = File(f, "meta.json.part")
        tmp.writeText(meta.json().toString())
        Files.move(tmp.toPath(), File(f, "meta.json").toPath(), StandardCopyOption.REPLACE_EXISTING)
        return meta
    }

    fun get(id: String): Meta? = read(folder(id))?.takeIf { it.id == id }

    fun list(): List<Meta> = dir.listFiles().orEmpty().mapNotNull { read(it) }.sortedBy { it.savedAt }

    @Synchronized fun remove(id: String): Boolean = get(id)?.let { File(folder(id), "video.${it.ext}").delete() && folder(id).deleteRecursively() } == true

    fun sweep(prefs: SharedPreferences, open: String? = null): Job? = if (!prefs.getBoolean(DeleteWatched.KEY, true)) null
        else CoroutineScope(Dispatchers.IO).launch { runCatching { DeleteWatched.run(this@SavedEpisodes, prefs.getString(SeenMarks.KEY, null), System.currentTimeMillis(), setOfNotNull(open)) } }

    fun freeBytes(): Long = dir.apply { mkdirs() }.usableSpace

    private fun read(f: File): Meta? = runCatching { Meta.of(JSONObject(File(f, "meta.json").readText())) }.getOrNull()
        ?.takeIf { File(f, "video.${it.ext}").isFile }

    companion object {
        fun of(context: Context) = SavedEpisodes(context.getExternalFilesDir(null) ?: context.filesDir)

        fun safe(id: String): String = URLEncoder.encode(id, "UTF-8").replace(".", "%2E").replace("*", "%2A")

        fun safeExt(ext: String): String = ext.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(8).ifEmpty { "mkv" }
    }
}

object DeleteWatched {
    const val KEY = "delete_watched"
    const val AFTER_MS = 24 * 60 * 60_000L

    fun run(store: SavedEpisodes, seenMarksJson: String?, now: Long, except: Set<String> = emptySet()): List<String> {
        val marks = SeenMarks.read(seenMarksJson)
        return store.list().filter { m -> m.id !in except && marks[m.id]?.let { it.on && it.at > m.savedAt && it.at + AFTER_MS < now } == true }.map { it.id }.filter { store.remove(it) }
    }
}
