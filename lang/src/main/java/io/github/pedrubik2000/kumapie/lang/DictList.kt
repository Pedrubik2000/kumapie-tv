package io.github.pedrubik2000.kumapie.lang

import android.os.SystemClock
import android.util.AtomicFile
import java.io.File
import java.io.IOException

internal class FileStamp(private val file: File, private val gapMs: Long = 1000L) {
    @Volatile private var seen = now()
    @Volatile private var checkedAt = 0L

    private fun now() = file.lastModified() xor (file.length() shl 40)

    fun changed(force: Boolean = false): Boolean {
        val t = SystemClock.uptimeMillis()
        if (!force && t - checkedAt < gapMs) return false
        checkedAt = t
        return now() != seen
    }

    fun mark() { seen = now() }

    fun write(text: String) {
        val f = AtomicFile(file)
        val out = f.startWrite()
        try {
            out.write(text.toByteArray())
            f.finishWrite(out)
        } catch (e: IOException) {
            f.failWrite(out)
            throw e
        }
        mark()
    }
}

internal fun withImported(list: List<YomitanDictionaries.Dict>, d: YomitanDictionaries.Dict, replacing: String?): Pair<List<YomitanDictionaries.Dict>, List<YomitanDictionaries.Dict>> {
    val gone = list.filter { it.folder == d.folder || it.folder == replacing || (it.title == d.title && it.lang == d.lang) }
    val at = list.indexOfFirst { it in gone }
    val put = d.copy(enabled = gone.firstOrNull()?.enabled ?: true)
    val rest = list.filterNot { it in gone }
    return (if (at < 0) rest + put else rest.toMutableList().apply { add(at, put) }) to gone
}

internal fun removeFolder(base: File, folder: String) {
    if (!folder.startsWith(".hdw-generation-")) File(base, folder).deleteRecursively()
}
