package androidx.media3.exoplayer

import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters

interface ExoPlayer : Player {
    var trackSelectionParameters: TrackSelectionParameters
        get() = TrackSelectionParameters()
        set(_) {}
}
