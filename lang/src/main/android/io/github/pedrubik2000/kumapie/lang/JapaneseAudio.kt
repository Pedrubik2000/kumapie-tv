package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class JapaneseAudio(private val context: Context) {
    val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "models/ja-audio.sqlite")
    private val cache get() = File(context.cacheDir, "ja-audio").apply { mkdirs() }
    private val fastDir = FastAudio.dir(context)
    private var db: SQLiteDatabase? = null
    private var fast: Pair<Long, FastAudio>? = null
    private var player: MediaPlayer? = null

    suspend fun recording(expression: String, reading: String): File? = withContext(Dispatchers.IO) {
        val key = key(expression, reading)
        cache.listFiles()?.firstOrNull { it.name.startsWith("$key.") && it.length() > 0 }?.let { return@withContext it }
        local(expression, reading).firstOrNull()?.let { (_, ext, bytes) -> return@withContext File(cache, "$key.$ext").apply { writeBytes(bytes) } }
        online(expression, reading)?.let { bytes -> return@withContext File(cache, "$key.mp3").apply { writeBytes(bytes) } }
        null
    }

    suspend fun recordings(expression: String, reading: String): List<Pair<String, File>> = withContext(Dispatchers.IO) {
        val key = key(expression, reading)
        val found = local(expression, reading).mapIndexed { i, (source, ext, bytes) ->
            source to File(cache, "$key-$i.$ext").apply { writeBytes(bytes) }
        }
        if (found.any { it.first == "jpod" }) found
        else found + listOfNotNull(online(expression, reading)?.let { "jpod" to File(cache, "$key-online.mp3").apply { writeBytes(it) } })
    }

    suspend fun play(f: File) = withContext(Dispatchers.Main) {
        runCatching {
            player?.release()
            player = MediaPlayer().apply { setDataSource(f.path); setOnCompletionListener { it.release(); if (player === it) player = null }; prepare(); start() }
        }.isSuccess
    }

    suspend fun play(expression: String, reading: String): Boolean = recording(expression, reading)?.let { play(it) } ?: false

    private fun key(expression: String, reading: String) = (expression + "|" + reading).hashCode().toUInt().toString(16)

    private fun fast(): FastAudio? {
        val stamp = File(fastDir, FastAudio.MANIFEST).lastModified()
        if (stamp == 0L) return null
        fast?.takeIf { it.first == stamp }?.let { return it.second }
        fast?.second?.close()
        fast = null
        return runCatching { FastAudio(fastDir) }.getOrNull()?.also { fast = stamp to it }
    }

    private fun tries(expression: String, reading: String) = buildList {
        if (reading.isNotBlank()) add(expression to reading)
        add(expression to "")
        if (reading.isNotBlank() && reading != expression) add(reading to "")
    }

    private fun fastLocal(expression: String, reading: String): List<Triple<String, String, ByteArray>>? = synchronized(this) {
        val f = fast() ?: return null
        runCatching {
            val out = LinkedHashMap<String, Triple<String, String, ByteArray>>()
            for ((t, r) in tries(expression, reading)) for (c in f.lookup(t, r)) {
                if (out.size < 8 && (r.isEmpty() || c.reading != null) && (t != expression || reading.isBlank() || c.reading == null || c.reading == reading)) out.getOrPut(c.source + "/" + c.path) { Triple(c.source, c.path.substringAfterLast('.', "opus"), f.bytes(c)) }
            }
            out.values.toList()
        }.getOrNull()
    }

    private fun local(expression: String, reading: String): List<Triple<String, String, ByteArray>> {
        fastLocal(expression, reading)?.let { return it }
        if (!file.exists()) return emptyList()
        val d = db ?: runCatching { SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()?.also { db = it } ?: return emptyList()
        val order = "CASE w.source WHEN 'nhk16' THEN 0 WHEN 'shinmeikai8' THEN 1 WHEN 'jpod' THEN 2 ELSE 3 END"
        val tries = tries(expression, reading).map { (t, r) -> if (r.isEmpty()) "w.term = ?" to arrayOf(t) else "w.term = ? AND w.reading = ?" to arrayOf(t, r) }
        val out = LinkedHashMap<String, Triple<String, String, ByteArray>>()
        for ((where, args) in tries) {
            d.rawQuery("SELECT a.data, w.file, w.source FROM words w JOIN audio a ON a.source = w.source AND a.file = w.file WHERE $where ORDER BY $order LIMIT 8", args).use { c ->
                while (c.moveToNext()) out.getOrPut(c.getString(2) + "/" + c.getString(1)) { Triple(c.getString(2), c.getString(1).substringAfterLast('.', "opus"), c.getBlob(0)) }
            }
        }
        return out.values.take(8)
    }

    private fun online(expression: String, reading: String): ByteArray? = runCatching {
        val url = "https://assets.languagepod101.com/dictionary/japanese/audiomp3.php?kanji=" + URLEncoder.encode(expression, "UTF-8") +
            if (reading.isNotBlank()) "&kana=" + URLEncoder.encode(reading, "UTF-8") else ""
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        try {
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.use { it.readBytes() }.takeIf { it.size > 1000 && it.size != NO_AUDIO_SIZE }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    companion object {
        private const val NO_AUDIO_SIZE = 52288
    }
}
