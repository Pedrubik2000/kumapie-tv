package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.player.LiveLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object SubsAhead {
    private const val READY = "subs_ready|"
    private const val TRIED = "subs_tried|"
    private const val RETRY_MS = 24 * 60 * 60_000L
    private const val FIT_MS = 120_000L
    private const val PLAY_WAIT_MS = 10_000L
    private val one = Mutex()

    fun ready(prefs: SharedPreferences): Set<String> =
        prefs.all.filter { (k, v) -> k.startsWith(READY) && v == true }.keys.map { it.removePrefix(READY) }.toSet()

    fun due(prefs: SharedPreferences, saved: List<SavedEpisodes.Meta>, now: Long): List<SavedEpisodes.Meta> =
        saved.filter { m -> !prefs.getBoolean(READY + m.id, false) && now - prefs.getLong(TRIED + m.id, 0L) > RETRY_MS }

    fun redo(prefs: SharedPreferences, saved: List<SavedEpisodes.Meta>, show: String, except: String?, songs: Boolean) {
        val again = saved.filter { it.show == show && it.id != except }
        for (m in again) {
            Jimaku.drop(m.show, null, FitKeys.episodeNumber(m.id), "", songs)
            if (!FitKeys.handed(prefs, m.id)) FitKeys.forgetFit(prefs, m.id)
        }
        prefs.edit().apply { again.forEach { remove(READY + it.id); remove(TRIED + it.id) } }.apply()
    }

    suspend fun run(prefs: SharedPreferences, store: SavedEpisodes, key: String, songs: Boolean, playing: () -> Boolean, allowed: () -> Boolean): Int = one.withLock {
        if (key.isBlank()) return 0
        var done = 0
        for (m in due(prefs, store.list(), System.currentTimeMillis())) {
            while (playing()) delay(PLAY_WAIT_MS)
            if (!allowed()) break
            val video = store.file(m.id)?.takeIf { it.exists() } ?: continue
            if (prepare(prefs, m, video, key, songs)) done++
        }
        done
    }

    private suspend fun prepare(prefs: SharedPreferences, m: SavedEpisodes.Meta, video: File, key: String, songs: Boolean): Boolean {
        prefs.edit().putLong(TRIED + m.id, System.currentTimeMillis()).apply()
        val episode = FitKeys.episodeNumber(m.id)
        val lines = try {
            Jimaku.lines(key, m.show, null, episode, "", songs = songs, id = m.id, prefs = prefs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.i("kumapie", "subtitles ahead: ${m.show} ${m.number}: $e")
            emptyList()
        }
        if (lines.isEmpty()) return false
        val fitted = fit(prefs, m, episode, key, songs, lines, video)
        prefs.edit().putBoolean(READY + m.id, true).apply()
        android.util.Log.i("kumapie", "subtitles ahead: ${m.show} ${m.number}: ${lines.size} lines, fit ${fitted ?: "none"}")
        return true
    }

    private suspend fun fit(prefs: SharedPreferences, m: SavedEpisodes.Meta, episode: Int?, key: String, songs: Boolean, lines: List<Jimaku.Line>, video: File): Double? {
        val live = LiveLines(null, others = { skip ->
            Jimaku.lines(key, m.show, null, episode, "", skip, songs = songs, id = m.id, prefs = prefs).map { Triple(it.start, it.end, it.text) }
        }, switched = { l -> Jimaku.keep(m.show, null, episode, "", l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) }) {
            lines.map { Triple(it.start, it.end, it.text) }
        }
        val fitter = Fitter(prefs, m.id, "", false, live)
        if (fitter.settled) return live.offset
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val nothing = java.util.concurrent.atomic.AtomicBoolean()
            live.withoutPlayer()
            scope.launch { live.run() }
            fitter.start(scope, video.toPath().toUri().toASCIIString(), refit = false) { if (it.starts.isEmpty() && it.ahead == null) nothing.set(true) }
            withTimeoutOrNull(FIT_MS) { while (live.fitted == null && !live.noLines && !nothing.get()) delay(500) }
            if (live.fitted == null) return null
            fitter.built = live.offset - fitter.startNudge
            fitter.save()
            return live.fitted
        } finally {
            fitter.close()
            scope.cancel()
        }
    }
}
