package androidx.media3.common

interface Player {
    val currentPosition: Long
    val duration: Long
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: Int
    val playbackParameters: PlaybackParameters
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
    fun setPlaybackSpeed(speed: Float)
    fun addListener(listener: Listener) {}

    interface Listener

    companion object {
        const val STATE_BUFFERING = 2
        const val STATE_READY = 3
        const val STATE_ENDED = 4
    }
}

class PlaybackParameters(val speed: Float)
