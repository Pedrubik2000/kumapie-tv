package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AudioSources

internal var Settings.popupWidth: Int
    get() = prefs.getInt("popup_width", 460)
    set(value) = prefs.edit().putInt("popup_width", value).apply()

internal var Settings.popupHeight: Int
    get() = prefs.getInt("popup_height", 650)
    set(value) = prefs.edit().putInt("popup_height", value).apply()

@Composable
internal fun PopupSize(settings: Settings) {
    val screen = LocalConfiguration.current
    var width by remember { mutableIntStateOf(settings.popupWidth) }
    var height by remember { mutableIntStateOf(settings.popupHeight) }
    StepperRow(tr("Max width"), tr("On the word card"), "$width dp") {
        width = nextSize(width, it, 240, maxOf(460, screen.screenWidthDp - 96))
        settings.popupWidth = width
    }
    StepperRow(tr("height").replaceFirstChar { it.uppercase() }, tr("On the word card"), "$height dp") {
        height = nextSize(height, it, 300, maxOf(650, screen.screenHeightDp))
        settings.popupHeight = height
    }
}

private fun nextSize(value: Int, direction: Int, min: Int, max: Int): Int {
    val next = value + direction * 10
    return when {
        next > max -> min
        next < min -> max
        else -> next
    }
}

private fun audioName(id: String) = when (id) {
    AudioSources.PACK -> tr("Word audio pack on this device")
    AudioSources.HUB -> tr("The PC at home")
    AudioSources.JPOD -> tr("JapanesePod101 (online)")
    AudioSources.VOICEVOX -> tr("Phone voice (VOICEVOX or Android)")
    else -> id
}

@Composable
internal fun WordAudioRows(settings: Settings) {
    val prefs = settings.prefs
    var order by remember { mutableStateOf(prefs.getString(AudioSources.KEY, null)) }
    fun save(value: String) {
        order = value
        prefs.edit().putString(AudioSources.KEY, value).apply()
    }
    val sources = AudioSources.rows(order)
    sources.forEachIndexed { i, (id, on) ->
        key(id) {
            val row = remember { FocusRequester() }
            var menu by remember { mutableStateOf(false) }
            var returning by remember { mutableStateOf(false) }
            val name = audioName(id)
            SetRow(name, "${i + 1} / ${sources.size}", Modifier.focusRequester(row), RowHint.OPEN, onOk = { menu = true }) {
                SetSwitch(on, it)
            }
            if (menu) SourceMenu(name, on, i, sources.size, onClose = { menu = false; returning = true },
                onToggle = { save(AudioSources.set(order, id, !on)) },
                onMove = { save(AudioSources.move(order, id, it)) })
            LaunchedEffect(returning) {
                if (returning) { row.focusSoon(); returning = false }
            }
        }
    }
}
