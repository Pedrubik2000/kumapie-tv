package io.github.pedrubik2000.kumapie.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import kotlin.math.roundToLong

class LinePreview(private val player: Player) {
    var origin by mutableStateOf<Long?>(null)
        private set
    var time by mutableStateOf<Double?>(null)
        private set
    private var until = 0L

    fun canPlay(start: Double, end: Double): Boolean {
        val from = (start * 1000).roundToLong().coerceAtLeast(0)
        return from < (end * 1000).roundToLong() && (player.duration <= 0 || from < player.duration)
    }

    fun start(start: Double, end: Double) {
        if (!canPlay(start, end) || origin != null) return
        val duration = player.duration
        val from = (start * 1000).roundToLong().coerceAtLeast(0)
        until = (end * 1000).roundToLong()
        if (duration > 0) until = minOf(until, duration)
        if (from >= until) return
        origin = player.currentPosition
        time = from / 1000.0
        player.seekTo(from)
        player.play()
    }

    fun tick() {
        if (player.currentPosition >= until || player.playbackState == Player.STATE_ENDED ||
            player.playerError != null || !player.playWhenReady) stop()
        else time = player.currentPosition / 1000.0
    }

    fun stop() {
        val at = origin ?: return
        player.pause()
        player.seekTo(at)
        time = null
        origin = null
    }
}
