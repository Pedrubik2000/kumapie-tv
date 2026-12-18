package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Recommended
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.io.File

private fun pickZips(): List<File> {
    val dialog = FileDialog(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? java.awt.Frame, tr("Import Japanese dictionaries (.zip)"), FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.setFilenameFilter { _, name -> name.endsWith(".zip", true) }
    dialog.isVisible = true
    return dialog.files.toList()
}

@Composable
fun DictionariesLinkRow(onOpen: () -> Unit) {
    val all by PcDicts.yomitan.all.collectAsState()
    Choice(tr("Dictionaries (Yomitan)"), tr("Import, order, hide and delete"), tr("Japanese %d  ›", all.count { it.enabled }), onOpen)
}

@Composable
fun DictionariesPage(onBack: () -> Unit) = SubtitlePage(tr("Dictionaries"), onBack) {
    val dicts = PcDicts.yomitan
    val scope = rememberCoroutineScope()
    val all by dicts.all.collectAsState()
    val lang = Lang.JAPANESE
    var said by remember { mutableStateOf(io.github.pedrubik2000.kumapie.lang.dictionaryEngineError().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<YomitanDictionaries.Dict?>(null) }
    fun run(work: suspend () -> String) { busy = true; scope.launch { said = runCatching { work() }.getOrElse { it.message.orEmpty() }; busy = false } }

    Line(tr("Dictionaries (Yomitan)"), Look.mincho(20.sp), Modifier.padding(bottom = 8.dp))
    DictProfilesRow()
    val mine = all.filter { it.lang == lang.code }
    if (mine.isEmpty()) Line(tr("No Japanese dictionaries yet. Download the recommended ones, or import Yomitan .zip files."),
        Look.body.copy(color = Look.muted, fontSize = 14.sp), Modifier.padding(bottom = 8.dp), maxLines = 2)
    mine.forEachIndexed { i, d ->
        Row(Modifier.fillMaxWidth().background(block(if (i % 2 == 0) 6 else 3)).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (deleting == d) {
                Column(Modifier.weight(1f)) {
                    Line(tr("Remove %s from all your devices?", d.title), Look.body.copy(fontSize = 16.sp))
                    Line(tr("It is deleted on every device that syncs with this one. You can import it again later."), Look.body.copy(color = Look.muted, fontSize = 12.sp))
                }
                Button(tr("Cancel")) { deleting = null }
                Button(tr("Remove"), primary = true) { scope.launch(Dispatchers.IO) { io.github.pedrubik2000.kumapie.lang.DictFollow.removeEverywhere(dicts, d.folder) }; deleting = null }
                return@Row
            }
            Column(Modifier.weight(1f)) {
                Line(d.title, Look.body.copy(fontSize = 16.sp))
                Line(d.kinds + (if (d.revision.isNotBlank()) " · ${d.revision}" else "") + (if (d.updatable) " · " + tr("updates itself") else ""),
                    Look.body.copy(color = Look.muted, fontSize = 12.sp))
            }
            Step("↑", i > 0) { dicts.move(d.folder, -1) }
            Step("↓", i < mine.lastIndex) { dicts.move(d.folder, 1) }
            Line(if (d.enabled) tr("On") else tr("Off"), Look.mono.copy(color = if (d.enabled) Look.accent else Look.muted, fontSize = 13.sp),
                Modifier.clicks { dicts.setEnabled(d.folder, !d.enabled) }.padding(horizontal = 14.dp, vertical = 12.dp))
            Line(tr("Delete"), Look.mono.copy(fontSize = 13.sp), Modifier.clicks { deleting = d }.padding(horizontal = 14.dp, vertical = 12.dp))
        }
    }
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (Recommended.of(lang).isNotEmpty()) Button(if (busy) tr("Working…") else tr("Download the recommended Japanese dictionaries"), primary = true) {
            if (!busy) run { dicts.installRecommended(lang) { said = it }.joinToString("\n") }
        }
        Button(tr("Import Japanese dictionaries (.zip)")) {
            if (!busy) run {
                val zips = withContext(Dispatchers.IO) { pickZips() }
                if (zips.isEmpty()) said else dicts.import(zips.map { android.net.Uri.fromFile(it) }, lang) { said = it }.joinToString("\n")
            }
        }
        if (all.any { it.updatable }) Button(tr("Check dictionaries for updates")) {
            if (!busy) run { dicts.update { said = it }.ifEmpty { listOf(tr("Every dictionary is up to date.")) }.joinToString("\n") }
        }
    }
    if (said.isNotEmpty()) Line(said, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp), maxLines = 6)
    PeerDicts()
}

@Composable
private fun Step(glyph: String, enabled: Boolean, onClick: () -> Unit) =
    Line(glyph, Look.body.copy(color = if (enabled) Look.ink else Look.muted.copy(alpha = 0.35f), fontSize = 20.sp),
        (if (enabled) Modifier.clicks(onClick) else Modifier).padding(horizontal = 12.dp, vertical = 6.dp))
