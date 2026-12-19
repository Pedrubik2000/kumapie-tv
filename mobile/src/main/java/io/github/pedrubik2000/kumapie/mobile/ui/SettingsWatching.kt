package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Subtitles
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.local.SubsAheadWorker
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.player.SKIP_MODES
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.player.skipLabel
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

private val MODES = listOf(Subtitles.HIDDEN, Subtitles.BLURRED, Subtitles.BOTH_BLURRED, Subtitles.TARGET, Subtitles.BOTH)

@Composable
internal fun WatchingSection(library: Library, learning: Set<String>, onColouring: () -> Unit) {
    val settings = library.settings
    Part("Subtitles")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        StepRow(tr("Subtitle display mode"), MODES.map { it.label(Lang.JAPANESE) }, { MODES.indexOf(settings.subtitles) },
            { settings.subtitles.label(Lang.JAPANESE) }) { settings.subtitles = MODES[it] }
        BlockSwitch(tr("Song lyrics: openings and endings show their lyrics when the subtitles have them"), { settings.songLyrics }) { settings.songLyrics = it }
    }
    if ("ja" in learning) {
        Part("Subtitle style")
        SubtitleStyleInline(settings)
    }
    Part("Player")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        StepRow(tr("Back / forward buttons"), STEP_SECONDS.map { "$it s" }, { STEP_SECONDS.indexOf(settings.seekStep) }) { settings.seekStep = STEP_SECONDS[it] }
        StepRow(tr("Skip songs by themselves"), SKIP_MODES.map(::skipLabel), { SKIP_MODES.indexOf(settings.skipSongs) }) { settings.skipSongs = SKIP_MODES[it] }
    }
    Part("Word colouring")
    WordColouringRow(settings, onColouring)
}

@Composable
internal fun ChargingSwitch() {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    BlockSwitch(tr("Prepare subtitles only while charging"), { SubsAheadWorker.whileCharging(app) }) { SubsAheadWorker.setWhileCharging(app, it) }
}

@Composable
internal fun BlockSwitch(text: String, read: () -> Boolean, write: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().background(block(6)).padding(start = 12.dp)) { SwitchRow(text, read, write) }

@Composable
private fun StepRow(label: String, options: List<String>, index: () -> Int, shown: (() -> String)? = null, pick: (Int) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val i = remember(tick) { index() }
    val value = remember(tick) { shown?.invoke() ?: options.getOrElse(i) { options.first() } }
    fun step(by: Int, wrap: Boolean) {
        val next = if (i < 0) 0 else if (wrap) (i + by).mod(options.size) else (i + by).coerceIn(options.indices)
        if (next != i) { pick(next); tick++ }
    }
    Row(Modifier.fillMaxWidth().background(block(6)).clickable { step(1, true) }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("‹", color = Colors.dim, fontSize = 20.sp, modifier = Modifier.clickable { step(-1, false) }.padding(horizontal = 12.dp, vertical = 10.dp))
        Text(value, color = Colors.text, fontSize = 13.sp, fontFamily = LookFonts.mono)
        Text("›", color = Colors.dim, fontSize = 20.sp, modifier = Modifier.clickable { step(1, false) }.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}
