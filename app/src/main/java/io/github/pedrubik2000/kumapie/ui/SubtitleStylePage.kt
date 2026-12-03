package io.github.pedrubik2000.kumapie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.delay

internal const val STYLE_SHARE = 0.38f

@Composable
internal fun SubtitleStylePage(settings: Settings, english: Boolean, onBack: () -> Unit, sample: Boolean = false) {
    val first = remember { FocusRequester() }
    var note by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = onBack)
    DisposableEffect(Unit) {
        settings.subtitleStyleOpen = true
        onDispose { settings.subtitleStyleOpen = false }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
    LaunchedEffect(note) {
        if (note != null) {
            delay(3000)
            note = null
        }
    }
    val rows = subtitleStyleRows(settings, tv = true, english = english)
    Box(Modifier.fillMaxSize().onBackKey(onBack = onBack).then(if (sample) Modifier.background(Arcade.background) else Modifier)) {
        if (sample) Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(1f - STYLE_SHARE), contentAlignment = Alignment.Center) { SubtitleSample(settings, true) }
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(STYLE_SHARE).background(Color.Black)) {
            Box(Modifier.fillMaxHeight().width(1.dp).background(Arcade.accent))
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 12.dp)) {
                Caps(tr(if (sample) "Subtitles" else "Options") + " › " + tr("Subtitle style"), color = Colors.dim, fontSize = 11.sp, mono = true,
                    modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 4.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    rows.forEachIndexed { i, r ->
                        r.group?.let { Caps(it, color = Arcade.accent, fontSize = 11.sp, mono = true, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp)) }
                        OptionRow(r.label, r.value, { r.step(1, true) }, { r.step(it, false) },
                            (if (i == 0) Modifier.focusRequester(first) else Modifier).alpha(if (r.note == null) 1f else 0.5f), r.note)
                    }
                    Spacer(Modifier.height(8.dp))
                    OptionRow(tr("Reset subtitle style"), null, { settings.resetSubtitleStyle(); note = tr("Back to default") }, note = note)
                }
                BareHints(listOf(moveHint("Choose", "↑↓"), moveHint("Change", "←→"), backHint(if (sample) "Subtitles" else "Options")))
            }
        }
    }
}
