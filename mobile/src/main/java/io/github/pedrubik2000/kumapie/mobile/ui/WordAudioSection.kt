package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AudioSources
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

private val AUDIO_SOURCE_NAMES = mapOf("pack" to "Word audio pack on this device", "hub" to "The PC at home", "jpod" to "JapanesePod101 (online)", "voicevox" to "Phone voice (VOICEVOX or Android)")

@Composable
internal fun VoiceSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val voices = remember { io.github.pedrubik2000.kumapie.mobile.local.NeuralVoices(context) }
    val lang = io.github.pedrubik2000.kumapie.data.Lang.JAPANESE
    val spec = io.github.pedrubik2000.kumapie.mobile.local.NeuralVoices.VOICES.getValue(lang)
    val state by remember { voices.state(lang) }.collectAsState(initial = null)
    var ready by remember { mutableStateOf(voices.isReady(lang)) }
    LaunchedEffect(state) { ready = voices.isReady(lang) }
    CapsLabel(tr("Word audio"), Modifier, Colors.dim)
    val prefs = remember { Settings(context).prefs }
    var order by remember { mutableStateOf(prefs.getString(AudioSources.KEY, null)) }
    fun save(v: String) { order = v; prefs.edit().putString(AudioSources.KEY, v).apply() }
    val sources = AudioSources.rows(order)
    Text(tr("Tried from the top. Long press the speaker to hear every recording."), fontSize = 12.sp, color = Colors.dim)
    sources.forEachIndexed { i, (id, on) ->
        Row(Modifier.background(block(if (i % 2 == 0) 6 else 3)).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(tr(AUDIO_SOURCE_NAMES.getValue(id)), fontSize = 15.sp, color = Colors.text, modifier = Modifier.weight(1f))
            IconButton(enabled = i > 0, onClick = { save(AudioSources.move(order, id, -1)) }) { Icon(Icons.Default.KeyboardArrowUp, tr("Up")) }
            IconButton(enabled = i < sources.lastIndex, onClick = { save(AudioSources.move(order, id, 1)) }) { Icon(Icons.Default.KeyboardArrowDown, tr("Down")) }
            LookSwitch(on) { save(AudioSources.set(order, id, it)) }
        }
    }
    when {
        ready -> Text(tr("%1\$s words without a recording: %2\$s's voice, on this device.", lang.displayName, spec.name), fontSize = 14.sp)
        state != null -> Text(tr("%1\$s voice: %2\$s", lang.displayName, state), fontSize = 14.sp, color = Colors.dim)
        else -> LookButton(onClick = { voices.download(lang) }) {
            CapsText(tr("Download %1\$s's %2\$s voice (about %3\$d MB, on Wi-Fi)", spec.name, lang.displayName, spec.mb))
        }
    }
    LookButton(onClick = {
        runCatching { context.startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS")) }
    }) { CapsText(tr("Speech settings")) }
}
