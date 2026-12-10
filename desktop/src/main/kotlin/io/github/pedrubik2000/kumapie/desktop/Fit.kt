package io.github.pedrubik2000.kumapie.desktop

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.lang.MkvAhead
import io.github.pedrubik2000.kumapie.lang.MkvIndex
import io.github.pedrubik2000.kumapie.player.LiveLines
import io.github.pedrubik2000.kumapie.player.SceneController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private object Unplayed : ExoPlayer {
    override val currentPosition = 0L
    override val duration = 0L
    override val isPlaying = false
    override val playWhenReady = false
    override val playbackState = 1
    override val playbackParameters = PlaybackParameters(1f)
    override fun seekTo(positionMs: Long) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun setPlaybackSpeed(speed: Float) = Unit
}

class PcFit(key: String, show: String, episode: Int?, file: String, songs: Boolean, lines: List<Jimaku.Line>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val live = LiveLines(Unplayed, jimaku = { lines.map { Triple(it.start, it.end, it.text) } }, others = { skip ->
        Jimaku.lines(key, show, null, episode, file, skip, songs = songs).map { Triple(it.start, it.end, it.text) }
    }, switched = { l -> Jimaku.keep(show, null, episode, file, l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) })
    private var built = 0.0
    private var applied = false

    private var basis = emptyList<Triple<Double, Double, String>>()

    val lines: List<Triple<Double, Double, String>> get() = basis
    val offset: Double get() = built

    suspend fun fit(video: String) {
        scope.launch { live.run() }
        live.onTracksChanged(Tracks(listOf(Tracks.Group(C.TRACK_TYPE_TEXT, listOf(Format("und", "", 0))))))
        val index = withContext(Dispatchers.IO) { MkvIndex.read(video) }
        val seeded = index.starts.isNotEmpty()
        live.seed(index.starts)
        val ahead = index.ahead?.let { a -> scope.launch(Dispatchers.IO) { MkvAhead.run(video, a, live::addAhead) { live.fitted != null || live.noLines || !scope.isActive } } }
        if (!seeded && ahead != null) withTimeoutOrNull(FIT_WAIT) { while (live.fitted == null && ahead.isActive && !live.noLines) delay(100) }
        if (seeded || ahead != null) withTimeoutOrNull(LANDING) { while (live.fitted == null && !live.noLines) delay(50) }
        built = live.offset
        basis = live.lines
    }

    fun landed(ctl: SceneController) {
        if (applied) return
        val fitted = live.fitted ?: return
        applied = true
        if (live.lines !== basis) return
        if (fitted != built) ctl.shift(fitted - built)
        built = fitted
    }

    fun close() = scope.cancel()

    private companion object {
        const val FIT_WAIT = 20_000L
        const val LANDING = 600L
    }
}
