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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.JimakuFix
import kotlinx.coroutines.launch

@Composable
internal fun SubtitleFileRows(fix: JimakuFix, onSearch: () -> Unit) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(fix.files != null) }
    var note by remember { mutableStateOf<String?>(null) }
    OptionRow(tr("Subtitle file"), fix.current() + if (open) " ▴" else " ▾", {
        open = !open
        if (open && fix.files == null) scope.launch { note = fix.open() }
    })
    if (!open) return
    Column(Modifier.padding(start = 20.dp)) {
        (note ?: tr("Asking Jimaku…").takeIf { fix.busy })?.let { Text(it, color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)) }
        fix.files?.forEachIndexed { i, f ->
            OptionRow("%02d  ".format(i + 1) + JimakuFix.fileName(f.first), JimakuRelease.format(f.first) + "  " + JimakuFix.fitLabel(fix.fits(f)),
                { scope.launch { note = fix.pick(f) } }, note = tr("in use").takeIf { f.first == fix.inUse })
        }
        OptionRow(tr("Always use this release for %s", fix.show), if (fix.always.isNotEmpty()) tr("on") else tr("off"),
            { fix.setAlways(fix.always.isEmpty()) }, note = fix.covered())
        OptionRow(tr("Search Jimaku…"), tr("other entries"), onSearch, pushes = true)
    }
}

@Composable
internal fun JimakuSearch(fix: JimakuFix, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val field = remember { FocusRequester() }
    var query by remember { mutableStateOf(fix.show) }
    var note by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { field.requestFocus(); note = fix.search(query) }
    Box(Modifier.fillMaxSize().onBackKey(onBack = onBack)) {
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.45f).background(Color.Black)) {
            Box(Modifier.fillMaxHeight().width(1.dp).background(Arcade.accent))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
                Caps(tr("Subtitle file") + " › " + tr("Search Jimaku"), color = Colors.dim, fontSize = 11.sp, mono = true,
                    modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp))
                TvTextField(query, { query = it }, { scope.launch { note = fix.search(query) } }, Modifier.fillMaxWidth().padding(bottom = 8.dp).focusRequester(field))
                (note ?: tr("Asking Jimaku…").takeIf { fix.busy })?.let { Text(it, color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)) }
                fix.entries?.forEachIndexed { i, e ->
                    OptionRow("%02d  ".format(i + 1) + e.second, null, { scope.launch { note = fix.useEntry(e.first); if (note == null) onBack() } }, note = e.third.take(40))
                }
            }
        }
        BareHints(listOf(moveHint("Choose", "↑↓"), backHint("Subtitle file")), Modifier.align(Alignment.BottomStart).fillMaxWidth(0.55f))
    }
}
