package io.github.pedrubik2000.kumapie.player

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Jimaku

class JimakuFix(private val live: LiveLines, private val prefs: SharedPreferences, private val show: String, private val episode: Int?, private val file: String, private val id: String? = null) {
    var files by mutableStateOf<List<Pair<String, String>>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private val key get() = prefs.getString("jimaku_key", "").orEmpty()
    private val songs get() = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true)

    suspend fun retry(): String? = attempt { Jimaku.lines(key, show, null, episode, file, songs = songs, id = id, prefs = prefs) }

    suspend fun open(): String? {
        if (busy) return null
        busy = true
        val r = try { io { Jimaku.files(key, show, null, episode, file, id, prefs) } } finally { busy = false }
        files = r.getOrNull()?.takeIf { it.isNotEmpty() }
        return if (files == null) Jimaku.why(show, episode, r.exceptionOrNull()) else null
    }

    suspend fun pick(f: Pair<String, String>): String? = attempt { Jimaku.picked(key, f, show, null, episode, file, songs) }.also { if (it == null) files = null }

    fun close() { files = null }

    private suspend fun attempt(block: suspend () -> List<Jimaku.Line>): String? {
        if (busy) return null
        busy = true
        val r = try { io { block() } } finally { busy = false }
        r.getOrNull()?.takeIf { it.isNotEmpty() }?.let { live.offer(it.map { l -> Triple(l.start, l.end, l.text) }) }
        return reason(show, episode, r)
    }

    private suspend fun <T> io(block: suspend () -> T): Result<T> = try {
        Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { block() })
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    companion object {
        fun reason(show: String, episode: Int?, r: Result<List<Jimaku.Line>>): String? =
            if (r.getOrNull().orEmpty().isEmpty()) Jimaku.why(show, episode, r.exceptionOrNull()) else null
    }
}
