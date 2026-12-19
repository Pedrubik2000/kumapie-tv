package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SpokenAudio

internal fun ExoPlayer.preferSpokenAudio(lang: String, context: Context) {
    trackSelectionParameters = trackSelectionParameters.buildUpon().setPreferredAudioLanguage(lang).build()
    val spoken = SpokenAudio(this, lang, context)
    addListener(object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            val overrides = trackSelectionParameters.overrides
            if (tracks.groups.none { it.type == C.TRACK_TYPE_AUDIO && it.mediaTrackGroup in overrides }) spoken.onTracksChanged(tracks)
        }
    })
}

internal fun Tracks.audioChoices() = groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
    (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
}

@Composable
internal fun AudioTrackRow(player: Player) {
    var current by remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { current = tracks }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val choices = current.audioChoices()
    if (choices.size < 2) return
    val at = choices.indexOfFirst { (group, i) -> group.isTrackSelected(i) }
    val label = choices.getOrNull(at)?.let { (group, i) ->
        val format = group.getTrackFormat(i)
        val name = listOfNotNull(format.language, format.label).distinct().joinToString(" ")
        "${at + 1}/${choices.size} ${name.take(26)}"
    } ?: tr("Off")
    fun step(by: Int) {
        val next = if (at < 0 && by < 0) choices.lastIndex else (at + by).mod(choices.size)
        val (group, i) = choices[next]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)).build()
    }
    OptionRow(tr("Audio"), label, { step(1) }, ::step)
}
