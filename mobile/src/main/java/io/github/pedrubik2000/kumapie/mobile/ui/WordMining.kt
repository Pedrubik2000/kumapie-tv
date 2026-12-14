package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.minedNote
import io.github.pedrubik2000.kumapie.lang.removeMined
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.SrsCards
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.player.SceneController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object WordMining {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val one = Mutex()
    val marks = mutableStateMapOf<String, Boolean>()
    var chip by mutableStateOf<Chip?>(null)
        private set

    class Job { @Volatile var cancelled = false; @Volatile var note = 0L }

    class Chip(val episode: String, val key: String, val job: Job?, val retry: (() -> Unit)?)

    @Volatile private var here: String? = null

    fun enter(episode: String) { here = episode }

    fun leave(episode: String) { if (here != episode) return; here = null; chip = null; marks.clear() }

    fun add(app: Context, library: Library, ctl: SceneController, key: String, build: suspend () -> Miner.Request): Job {
        val job = Job()
        marks[key] = false
        chip = Chip(ctl.episode.id, key, job, null)
        scope.launch { write(app, library, ctl, key, job, build) }
        return job
    }

    private suspend fun write(app: Context, library: Library, ctl: SceneController, key: String, job: Job, build: suspend () -> Miner.Request) {
        val known = library.languages.of(ctl.lang).known
        val done = runCatching {
            val request = build()
            one.withLock { if (job.cancelled) 0L else library.miner.mineCard(request) {}.second }
        }
        val note = done.getOrDefault(0L)
        when {
            done.isFailure -> {
                Log.w("kumapie", "word not added: ${done.exceptionOrNull()}")
                if (here == ctl.episode.id) { marks[key] = true; chip = Chip(ctl.episode.id, key, null) { add(app, library, ctl, key, build) } }
            }
            note == 0L -> marks.remove(key)
            job.cancelled -> { marks.remove(key); removeCard(app, library, ctl, note) }
            else -> {
                job.note = note
                runCatching { known.mined(note, ctl, pcColours = false) }.onFailure { Log.w("kumapie", "mined card not read: $it") }
                marks.remove(key)
            }
        }
    }

    fun undo(app: Context, library: Library, ctl: SceneController, job: Job) {
        job.cancelled = true
        chip = null
        if (job.note != 0L) scope.launch { removeCard(app, library, ctl, job.note) }
    }

    fun dismiss() { chip = null }

    fun remove(app: Context, library: Library, ctl: SceneController, note: Long) { scope.launch { removeCard(app, library, ctl, note) } }

    private suspend fun removeCard(app: Context, library: Library, ctl: SceneController, note: Long) {
        val known = library.languages.of(ctl.lang).known
        if (!known.removeMined(note)) return Toast.makeText(app, tr("Couldn't remove the card"), Toast.LENGTH_SHORT).show()
        repaintWords(ctl, known)
        Toast.makeText(app, tr("Card removed"), Toast.LENGTH_SHORT).show()
    }
}
