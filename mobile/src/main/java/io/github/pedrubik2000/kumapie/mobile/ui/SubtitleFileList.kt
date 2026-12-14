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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.JimakuFix
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch

@Composable
internal fun SubtitleFileList(fix: JimakuFix) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(fix.files != null) }
    var searching by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    FileRow(tr("Subtitle file"), null, fix.current() + if (open) " ▴" else " ▾") {
        open = !open
        if (open && fix.files == null) scope.launch { note = fix.open() }
    }
    if (!open) return
    Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        (note ?: tr("Asking Jimaku…").takeIf { fix.busy })?.let { Text(it, color = Colors.dim, fontSize = 12.sp) }
        if (searching) {
            JimakuSearchList(fix, { note = it }) { searching = false }
            return@Column
        }
        fix.files?.forEach { f ->
            FileRow((if (f.first == fix.inUse) "● " else "") + JimakuFix.fileName(f.first) + "  " + JimakuRelease.format(f.first), f.first, JimakuFix.fitLabel(fix.fits(f))) {
                scope.launch { note = fix.pick(f) }
            }
        }
        Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(tr("Always use this release for %s", fix.show), color = Colors.text, fontSize = 14.sp)
                fix.covered()?.let { Text(it, color = Colors.dim, fontSize = 12.sp, fontFamily = LookFonts.mono) }
            }
            LookSwitch(fix.always.isNotEmpty()) { fix.setAlways(it) }
        }
        Text(tr("Search Jimaku…"), color = Colors.accent, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { searching = true }.padding(12.dp))
    }
}

@Composable
internal fun JimakuSearchList(fix: JimakuFix, onNote: (String?) -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(fix.show) }
    androidx.compose.runtime.LaunchedEffect(Unit) { onNote(fix.search(query)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LookField(query, { query = it }, tr("Title"), Modifier.weight(1f), singleLine = true)
        Pill(tr("Search"), { scope.launch { onNote(fix.search(query)) } }, enabled = !fix.busy)
    }
    fix.entries?.forEach { e ->
        FileRow(e.second, e.third, null) { scope.launch { val n = fix.useEntry(e.first); onNote(n); if (n == null) onDone() } }
    }
    Pill(tr("Cancel"), onDone, Modifier.fillMaxWidth())
}

@Composable
private fun FileRow(label: String, sub: String?, value: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(block(6)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = Colors.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub?.let { Text(it, color = Colors.dim, fontSize = 11.sp, fontFamily = LookFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        value?.let { Text(it, color = Colors.text, fontSize = 12.sp, fontFamily = LookFonts.mono) }
    }
}
