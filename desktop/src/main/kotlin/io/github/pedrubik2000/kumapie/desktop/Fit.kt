package io.github.pedrubik2000.kumapie.desktop

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.lang.FitKeys
import io.github.pedrubik2000.kumapie.lang.Fitter
import io.github.pedrubik2000.kumapie.player.LiveLines
import io.github.pedrubik2000.kumapie.player.SceneController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PcFit(private val prefs: SharedPreferences, private val id: String, key: String, private val show: String, private val episode: Int?, private val file: String,
            private val songs: Boolean, lines: List<Jimaku.Line>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val live = LiveLines(null, jimaku = { lines.map { Triple(it.start, it.end, it.text) } }, others = { skip ->
        Jimaku.lines(key, show, null, episode, file, skip, songs = songs, id = id, prefs = prefs).map { Triple(it.start, it.end, it.text) }
    }, switched = { l -> Jimaku.keep(show, null, episode, file, l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) })
    private val fitter = Fitter(prefs, id, file, true, live)
    private var built = 0.0
    private var applied = false

    private var basis = emptyList<Triple<Double, Double, String>>()

    val lines: List<Triple<Double, Double, String>> get() = basis
    val offset: Double get() = built

    suspend fun fit(video: String, torrent: Boolean): Boolean {
        live.withoutPlayer()
        scope.launch { live.run() }
        val t0 = System.currentTimeMillis()
        fitter.start(scope, video, refit = false) { android.util.Log.i("kumapie", "mkv index: ${it.starts.size} line starts in ${System.currentTimeMillis() - t0} ms${if (torrent) " (torrent)" else ""}") }
        val aligned = fitter.waitForFit(torrent)
        android.util.Log.i("kumapie", "start fit: ${if (aligned) "aligned" else "none"} after ${System.currentTimeMillis() - t0} ms")
        built = live.offset
        basis = live.lines
        fitter.built = built - fitter.startNudge
        fitter.save()
        return aligned
    }

    fun landed(ctl: SceneController) {
        if (applied) return
        val fitted = live.fitted ?: return
        applied = true
        if (FitKeys.handed(prefs, fitter.id)) return
        if (live.lines === basis && fitted != built) ctl.shift(fitted - built)
        built = fitted
        fitter.built = fitted
        fitter.save()
    }

    fun play(video: String, length: Double?, audio: String, errors: List<String>) = io.github.pedrubik2000.kumapie.lang.Plays.of(live, show, episode, video, "",
        Jimaku.inUse(show, null, episode, file, songs), false, length, FitKeys.nudge(prefs, id), errors, audio = audio)

    private val closed = java.util.concurrent.atomic.AtomicBoolean()

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        fitter.close()
        scope.cancel()
    }
}
