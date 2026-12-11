package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.media.MediaPlayer
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AudioSources.Candidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class JapaneseAudio(private val context: Context) {
    val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "models/ja-audio.sqlite")
    private val cache get() = File(context.cacheDir, "ja-audio").apply { mkdirs() }
    private val fastDir = FastAudio.dir(context)
    private var db: SQLiteDatabase? = null
    private var player: MediaPlayer? = null
    private val misses = AudioSources.Misses()

    fun order(): List<String> = AudioSources.on(Settings(context).prefs.getString(AudioSources.KEY, null))

    suspend fun recording(expression: String, reading: String, online: Boolean = true): File? = withContext(Dispatchers.IO) {
        val order = order().filter { online || it != AudioSources.JPOD }
        val key = key(expression, "$reading|$order|${AudioSources.pack(fastDir)?.version}")
        cache.listFiles()?.firstOrNull { it.name.startsWith("$key.") && it.length() > 0 }?.let { return@withContext it }
        misses.find(key) {
            AudioSources.gather(order, sources(expression, reading, order, all = false), all = false)
                .firstNotNullOfOrNull { c -> runCatching { c.bytes() }.getOrNull()?.let { c to it } }
                ?.let { (c, bytes) -> File(cache, "$key.${c.ext}").apply { writeBytes(bytes) } }
        }
    }

    suspend fun recordings(expression: String, reading: String): List<Candidate> = withContext(Dispatchers.IO) {
        val order = order()
        AudioSources.gather(order, sources(expression, reading, order, all = true), all = true)
    }

    suspend fun play(c: Candidate): Boolean {
        val f = withContext(Dispatchers.IO) {
            runCatching { c.bytes() }.getOrNull()?.let { File(cache, "pick.${c.ext}").apply { writeBytes(it) } }
        } ?: return false
        return play(f)
    }

    suspend fun play(f: File) = withContext(Dispatchers.Main) {
        runCatching {
            player?.release()
            player = MediaPlayer().apply { setDataSource(f.path); setOnCompletionListener { it.release(); if (player === it) player = null }; prepare(); start() }
        }.isSuccess
    }

    suspend fun play(expression: String, reading: String, online: Boolean = true): Boolean = recording(expression, reading, online)?.let { play(it) } ?: false

    private fun key(expression: String, reading: String) = (expression + "|" + reading).hashCode().toUInt().toString(16)

    private fun sources(expression: String, reading: String, order: List<String>, all: Boolean): Map<String, () -> List<Candidate>> {
        val pack = AudioSources.pack(fastDir)
        val local by lazy { if (pack != null) AudioSources.packCandidates(pack, expression, reading) else old(expression, reading) }
        return mapOf(
            AudioSources.PACK to { local },
            AudioSources.HUB to { if (pack != null && AudioSources.PACK in order) emptyList() else hub(expression, reading, all) },
            AudioSources.JPOD to {
                if (all && AudioSources.PACK in order && local.any { it.name == AudioSources.JPOD_NAME }) emptyList() else AudioSources.jpodCandidates(expression, reading)
            },
        )
    }

    private fun hub(expression: String, reading: String, all: Boolean): List<Candidate> {
        val p = SharePeer.peer(context) ?: return emptyList()
        val address = DeviceSync.withPort(p.address)
        val me = Progress.of(context).device
        return if (all) AudioSources.hubCandidates(address, me, p.secret, expression, reading) else AudioSources.hubBest(address, me, p.secret, expression, reading)
    }

    private fun old(expression: String, reading: String): List<Candidate> = synchronized(this) {
        if (!file.exists()) return emptyList()
        val d = db ?: runCatching { SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()?.also { db = it } ?: return emptyList()
        val order = "CASE w.source WHEN 'nhk16' THEN 0 WHEN 'shinmeikai8' THEN 1 WHEN 'jpod' THEN 2 ELSE 3 END"
        val tries = buildList {
            if (reading.isNotBlank()) add("w.term = ? AND w.reading = ?" to arrayOf(expression, reading))
            add("w.term = ?" to arrayOf(expression))
            if (reading.isNotBlank() && reading != expression) add("w.term = ?" to arrayOf(reading))
        }
        val out = LinkedHashMap<String, Candidate>()
        for ((where, args) in tries) {
            d.rawQuery("SELECT a.data, w.file, w.source FROM words w JOIN audio a ON a.source = w.source AND a.file = w.file WHERE $where ORDER BY $order LIMIT 8", args).use { c ->
                while (c.moveToNext()) {
                    val bytes = c.getBlob(0)
                    val source = c.getString(2)
                    out.getOrPut(source + "/" + c.getString(1)) { Candidate(OLD_NAMES[source] ?: source, c.getString(1).substringAfterLast('.', "opus")) { bytes } }
                }
            }
        }
        return out.values.take(8)
    }

    companion object {
        private val OLD_NAMES = mapOf("nhk16" to "NHK 2016", "shinmeikai8" to "Shinmeikai 8", "jpod" to AudioSources.JPOD_NAME, "forvo" to "Forvo")
    }
}
