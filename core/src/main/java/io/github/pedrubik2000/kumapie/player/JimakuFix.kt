package io.github.pedrubik2000.kumapie.player

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import io.github.pedrubik2000.kumapie.i18n.tr

class JimakuFix(private val live: LiveLines?, private val prefs: SharedPreferences, val show: String, private val episode: Int?, private val file: String, private val id: String? = null) {
    var files by mutableStateOf<List<Pair<String, String>>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var entries by mutableStateOf<List<Triple<Int, String, String>>?>(null)
        private set
    var always by mutableStateOf(JimakuRelease.always(prefs, show))
        private set
    val inUse: String get() = Jimaku.inUse(show, null, episode, file, songs)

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

    suspend fun pick(f: Pair<String, String>): String? {
        if (busy) return null
        return attempt { Jimaku.picked(key, f, show, null, episode, file, songs) }.also { if (it == null) changed(show, id) }
    }

    fun close() { files = null; entries = null }

    fun fits(f: Pair<String, String>): Boolean? = Jimaku.checked[f.second]

    fun covered(): String? = always.ifEmpty { inUse.takeIf { it.isNotEmpty() }?.let(JimakuRelease::releaseOf).orEmpty() }.takeIf { it.isNotEmpty() }
        ?.let { JimakuRelease.covers(Jimaku.entryFiles, it) }?.takeIf { it.second > 0 }?.let { tr("%1\$d of %2\$d ep", it.first, it.second) }

    fun current(): String = inUse.takeIf { it.isNotEmpty() }?.let { fileName(it) + " · " + JimakuRelease.format(it) } ?: "Jimaku"

    fun setAlways(on: Boolean) {
        always = if (on && inUse.isNotEmpty()) JimakuRelease.releaseOf(inUse) else ""
        prefs.edit().apply { if (always.isEmpty()) remove(JimakuRelease.ALWAYS + show) else putString(JimakuRelease.ALWAYS + show, always) }.apply()
        changed(show, id)
    }

    suspend fun search(query: String): String? {
        if (busy) return null
        busy = true
        val r = try { io { Jimaku.entries(key, query) } } finally { busy = false }
        entries = r.getOrNull()
        return r.exceptionOrNull()?.let { it.message ?: "$it" } ?: if (entries.isNullOrEmpty()) tr("Jimaku has no files for %s", query) else null
    }

    suspend fun useEntry(entry: Int): String? {
        prefs.edit().putString(JimakuRelease.ENTRY + show, "$entry").apply()
        Jimaku.forgetMiss(show)
        entries = null
        changed(show, id)
        return open()
    }

    private suspend fun attempt(block: suspend () -> List<Jimaku.Line>): String? {
        if (busy) return null
        busy = true
        val r = try { io { block() } } finally { busy = false }
        r.getOrNull()?.takeIf { it.isNotEmpty() }?.let { live?.offer(it.map { l -> Triple(l.start, l.end, l.text) }) }
        return reason(show, episode, r)
    }

    private suspend fun <T> io(block: suspend () -> T): Result<T> = try {
        Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { block() })
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    companion object {
        fun reason(show: String, episode: Int?, r: Result<List<Jimaku.Line>>): String? =
            if (r.getOrNull().orEmpty().isEmpty()) Jimaku.why(show, episode, r.exceptionOrNull()) else null

        fun fileName(name: String): String = JimakuRelease.group(name) ?: name.substringAfterLast('/').substringBeforeLast('.')

        fun fitLabel(fits: Boolean?): String = when (fits) { true -> "✓ " + tr("fits"); false -> "✗ " + tr("doesn't fit"); null -> "– " + tr("not checked") }

        fun pinned(prefs: SharedPreferences, show: String): String? = JimakuRelease.always(prefs, show).ifEmpty { null }?.let { tr("always %s", it) }
            ?: prefs.getString(JimakuRelease.ENTRY + show, null)?.let { tr("Jimaku entry %s", it) }

        @Volatile var changed: (String, String?) -> Unit = { _, _ -> }

        fun forget(prefs: SharedPreferences, show: String) { prefs.edit().remove(JimakuRelease.ALWAYS + show).remove(JimakuRelease.ENTRY + show).apply(); Jimaku.forgetMiss(show); changed(show, null) }
    }
}
