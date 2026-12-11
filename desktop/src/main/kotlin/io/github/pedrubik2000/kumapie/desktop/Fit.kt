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

class PcFit(private val prefs: SharedPreferences, id: String, key: String, show: String, episode: Int?, file: String, songs: Boolean, lines: List<Jimaku.Line>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val live = LiveLines(null, jimaku = { lines.map { Triple(it.start, it.end, it.text) } }, others = { skip ->
        Jimaku.lines(key, show, null, episode, file, skip, songs = songs).map { Triple(it.start, it.end, it.text) }
    }, switched = { l -> Jimaku.keep(show, null, episode, file, l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) })
    private val fitter = Fitter(prefs, id, file, true, live)
    private var built = 0.0
    private var applied = false

    private var basis = emptyList<Triple<Double, Double, String>>()

    val lines: List<Triple<Double, Double, String>> get() = basis
    val offset: Double get() = built

    suspend fun fit(video: String) {
        live.withoutPlayer()
        scope.launch { live.run() }
        fitter.start(scope, video, refit = false)
        fitter.waitForFit()
        built = live.offset
        basis = live.lines
        fitter.built = built - fitter.startNudge
        fitter.save()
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

    fun close() {
        fitter.close()
        scope.cancel()
    }
}
