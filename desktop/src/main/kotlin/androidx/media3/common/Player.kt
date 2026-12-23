package androidx.media3.common

import androidx.media3.common.text.CueGroup

interface Player {
    val currentPosition: Long
    val duration: Long
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: Int
    val playerError: Throwable? get() = null
    val playbackParameters: PlaybackParameters
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
    fun setPlaybackSpeed(speed: Float)
    fun addListener(listener: Listener) {}
    fun removeListener(listener: Listener) {}

    class PositionInfo(val positionMs: Long)

    interface Listener {
        fun onTracksChanged(tracks: Tracks) {}
        fun onPositionDiscontinuity(oldPosition: PositionInfo, newPosition: PositionInfo, reason: Int) {}
        fun onCues(cueGroup: CueGroup) {}
    }

    companion object {
        const val STATE_BUFFERING = 2
        const val STATE_READY = 3
        const val STATE_ENDED = 4
    }
}

class PlaybackParameters(val speed: Float)
