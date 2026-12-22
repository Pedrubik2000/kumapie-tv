package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import io.github.pedrubik2000.kumapie.data.Subtitles as SubtitleMode
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun Options(ctl: SceneController, player: Player, seekStep: Int, onSeekStep: (Int) -> Unit, onUpright: (() -> Unit)? = null, uprightNow: Boolean = false,
                    onShift: ((Double) -> Unit)? = null, shifted: Double? = null, onReset: (() -> Unit)? = null,
                    onReport: (() -> Unit)? = null, fix: io.github.pedrubik2000.kumapie.player.JimakuFix? = null,
                    discussion: io.github.pedrubik2000.kumapie.player.EpisodeDiscussion? = null) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()
        .padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        io.github.pedrubik2000.kumapie.player.DiscussionButton(discussion, ctl::pause) { label, open -> GlassChip(label, false, open) }
        OptionRow(tr("Primed Listening: wait before each line (read, then play)"), ctl.pauseAtSceneStart, ctl::togglePauseAtSceneStart)
        OptionRow(tr("Pause after each line"), ctl.pauseAtSceneEnd, ctl::togglePauseAtSceneEnd)
        OptionRow(tr("Wait only on lines with a new or due word"), ctl.playThroughKnown, ctl::togglePlayThroughKnown)
        OptionRow(tr("Lookup only: no word colours"), ctl.plainWords, ctl::togglePlainWords)
        OptionRow(tr("Slow (0.75x)"), ctl.slow, ctl::toggleSlow)
        AudioTracks(player)
        if (onUpright != null) OptionRow(tr("Upright: line by line, swipe left"), uprightNow, onUpright)
        Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(tr("Back / forward buttons"), color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            io.github.pedrubik2000.kumapie.player.STEP_SECONDS.forEach { s ->
                GlassChip("$s S", seekStep == s) { onSeekStep(s) }
            }
        }
        var skipSongs by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(ctl.settings.skipSongs) }
        Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(tr("Skip songs by themselves"), color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            io.github.pedrubik2000.kumapie.player.SKIP_MODES.forEach { m ->
                GlassChip(io.github.pedrubik2000.kumapie.player.skipLabel(m), skipSongs == m) { skipSongs = m; ctl.settings.skipSongs = m }
            }
        }
        if (onShift != null) {
            CapsLabel(tr("Subtitle timing") + (shifted?.takeIf { it != 0.0 }?.let { tr(" (moved %+.1f s so far)").format(java.util.Locale.ROOT, it) } ?: ""),
                Modifier.padding(top = 14.dp, bottom = 4.dp), Colors.dim)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(-1.0, -0.5, -0.1, 0.1, 0.5, 1.0).forEach { s ->
                    GlassChip("%+.1f S".format(java.util.Locale.ROOT, s), false) { onShift(s) }
                }
            }
            Text(tr("− shows the subtitles earlier, + later. Every line of the episode moves."), color = Colors.dim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (onReset != null) GlassChip(tr("Reset sync").uppercase(), false, onReset)
                if (onReport != null) GlassChip(tr("Report subtitle timing").uppercase(), false, onReport)
            }
        }
        CapsLabel(tr("Subtitles"), Modifier.padding(top = 14.dp, bottom = 4.dp), Colors.dim)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(SubtitleMode.HIDDEN, SubtitleMode.BLURRED, SubtitleMode.BOTH_BLURRED, SubtitleMode.TARGET, SubtitleMode.BOTH).forEach { m ->
                GlassChip(m.label(ctl.lang), ctl.subtitles == m) { ctl.changeSubtitles(m) }
            }
        }
        fix?.let { SubtitleFileList(it) }
        SubtitleStyleLink(ctl)
        Text(
            tr("Tap the line number at the top: all lines, to jump to one · tap the video: play / pause · swipe ← →: next / previous line · double-tap: replay the line" +
                " · ⟲ ⟳ in the middle: the line before / after if it's that close, else back / forward (seconds set here) · Skip intro / ending: shown in a song's first seconds · tap the subtitles: play / pause (the mode is set here; blurred ones are readable while paused) · " +
                "tap a word: its meaning, then tap the words of the German definition too · " +
                "paused, long-press a subtitle and drag over a word: add it to your personal dictionary."),
            color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

internal fun audioChoices(tracks: Tracks) = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
    (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
}

@Composable
internal fun AudioTracks(player: Player, wide: Boolean = false) {
    val current = remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { current.value = tracks }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val choices = remember(current.value) { audioChoices(current.value) }
    if (wide) {
        val labels = choices.mapIndexed { n, (group, i) ->
            val format = group.getTrackFormat(i)
            val language = format.language?.let { java.util.Locale.forLanguageTag(it).displayLanguage }
            listOfNotNull(language, format.label).distinct().joinToString(" · ").ifBlank { "#${n + 1}" }
        }
        val currentIndex = choices.indexOfFirst { (group, i) -> group.isTrackSelected(i) }
        if (choices.isNotEmpty()) PanelChoices(tr("Audio"), labels, currentIndex) { n ->
            val (group, i) = choices[n]
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)).build()
        }
        return
    }
    if (choices.size < 2) return
    CapsLabel(tr("Audio"), Modifier.padding(top = 14.dp, bottom = 4.dp), Colors.dim)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        choices.forEachIndexed { number, (group, index) ->
            val format = group.getTrackFormat(index)
            val name = listOfNotNull(format.language, format.label).distinct().joinToString(" · ").take(28)
            GlassChip("${number + 1} $name".trim(), group.isTrackSelected(index)) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
            }
        }
    }
}

@Composable
private fun OptionRow(label: String, on: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
        LookSwitch(on) { toggle() }
    }
}
