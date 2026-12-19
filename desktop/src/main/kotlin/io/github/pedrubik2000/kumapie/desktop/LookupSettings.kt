package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import io.github.pedrubik2000.kumapie.lang.DictProfiles
import io.github.pedrubik2000.kumapie.ui.block

internal var Settings.popupWidth: Int
    get() = prefs.getInt("popup_width", 460)
    set(value) = prefs.edit().putInt("popup_width", value).apply()

internal var Settings.popupHeight: Int
    get() = prefs.getInt("popup_height", 650)
    set(value) = prefs.edit().putInt("popup_height", value).apply()

@Composable
internal fun LookupSettings(settings: Settings) {
    Part(tr("Popup"))
    val version by DictProfiles.version.collectAsState()
    key(version, Hd.ready) {
        PopupDimension(tr("Max width"), "popupWidthPx", settings.popupWidth, 280..1200) { settings.popupWidth = it }
        PopupDimension(tr("Height"), "popupHeightPx", settings.popupHeight, 200..900) { settings.popupHeight = it }
    }
    var style by remember { mutableStateOf(settings.frequencyStyle) }
    Choice(tr("Word frequency"), tr("On the word card"), if (style == "lists") tr("By list") else tr("Bar")) {
        style = if (style == "lists") "bar" else "lists"
        settings.frequencyStyle = style
    }
    Hint(tr("On the word card, click a dictionary name to remember whether it opens expanded."))
    Part(tr("Word audio"))
    WordAudioRows(settings)
}

@Composable
private fun PopupDimension(label: String, option: String, fallback: Int, range: IntRange, save: (Int) -> Unit) {
    val initial = remember { (if (Hd.ready) (Hd.option(option) as? Number)?.toInt() else null) ?: fallback.coerceIn(range) }
    var valid by remember { mutableStateOf(true) }
    Field("$label (${range.first}–${range.last} px)", initial.toString(), filter = { it.filter(Char::isDigit).take(4) }, width = 96.dp) {
        val value = it.toIntOrNull()
        valid = value != null && value in range
        if (value != null && value in range) {
            save(value)
            Hd.updatePopup(option) { value }
        }
    }
    if (!valid) Hint(tr("Outside the range. The popup keeps its last size."))
}

@Composable
private fun Hint(text: String) = Line(text, Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, bottom = 4.dp), maxLines = 2)

@Composable
private fun WordAudioRows(settings: Settings) {
    val prefs = settings.prefs
    var order by remember { mutableStateOf(prefs.getString(AudioSources.KEY, null)) }
    fun save(value: String) {
        order = value
        prefs.edit().putString(AudioSources.KEY, value).apply()
        Hd.updateAudio(value)
    }
    val rows = AudioSources.rows(order)
    Hint(tr("Tried from the top. Long press the speaker to hear every recording."))
    rows.forEachIndexed { i, (id, on) ->
        val label = when (id) {
            AudioSources.PACK -> tr("Word audio pack on this device")
            AudioSources.HUB -> tr("The PC at home (word card)")
            AudioSources.JPOD -> tr("JapanesePod101 (online)")
            else -> tr("Computer voice (Hachidori)")
        }
        Row(Modifier.fillMaxWidth().background(block(if (i % 2 == 0) 6 else 3)).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(label, Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
            MoveSource("↑", i > 0) { save(AudioSources.move(order, id, -1)) }
            MoveSource("↓", i < rows.lastIndex) { save(AudioSources.move(order, id, 1)) }
            Line(if (on) tr("On") else tr("Off"), Look.mono.copy(color = if (on) Look.accent else Look.muted),
                Modifier.clicks { save(AudioSources.set(order, id, !on)) }.padding(14.dp))
        }
    }
}

@Composable
private fun MoveSource(label: String, enabled: Boolean, move: () -> Unit) {
    val action = if (enabled) Modifier.clicks(move) else Modifier
    Line(label, Look.mono.copy(color = if (enabled) Look.ink else Look.muted), action.padding(14.dp))
}
