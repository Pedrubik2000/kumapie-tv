package io.github.pedrubik2000.kumapie.player

import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import kotlin.math.abs

class AudioJump(private val seekTo: (Long) -> Unit) : AnalyticsListener {
    private var spot = -1L

    fun back(atMs: Long, jumpMs: Long): Long? {
        if (jumpMs < MIN_JUMP_MS) return null
        if (spot >= 0 && abs(atMs - spot) < SAME_MS) return null
        spot = atMs
        return atMs
    }

    override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
        val e = audioSinkError as? AudioSink.UnexpectedDiscontinuityException ?: return
        val at = eventTime.currentPlaybackPositionMs
        val to = back(at, (e.actualPresentationTimeUs - e.expectedPresentationTimeUs) / 1000)
        android.util.Log.w("kumapie", "audio jump: +${(e.actualPresentationTimeUs - e.expectedPresentationTimeUs) / 1000} ms at $at ms -> ${to ?: "plays on"}")
        if (to != null) seekTo(to)
    }

    companion object {
        const val MIN_JUMP_MS = 2_000L
        const val SAME_MS = 5_000L
    }
}
