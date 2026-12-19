package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.Tr
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DictFollow
import io.github.pedrubik2000.kumapie.lang.Recommended
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun YomitanSection(library: Library) {
    val dicts = library.yomitan
    val scope = rememberCoroutineScope()
    val all by dicts.all.collectAsState()
    val langs = Lang.SHOWN
    var lang by remember { mutableStateOf(langs.first()) }
    var said by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<YomitanDictionaries.Dict?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            said = dicts.import(uris, lang) { said = it }.joinToString("\n")
            busy = false
        }
    }

    DictProfilesRow(dicts, all)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (langs.size > 1) langs.forEach { l ->
            LookChip(selected = lang == l, onClick = { lang = l }, label = { Text(tr(l.name)) })
        }
    }
    val mine = all.filter { it.lang == lang.code }
    val langName = tr(lang.name).let { if (Tr.spanish) it.lowercase() else it }
    if (mine.isEmpty()) Text(tr("No %s dictionaries yet. Import Yomitan .zip files (e.g. kty-de-en for German, Jitendex for Japanese).", langName),
        fontSize = 14.sp, color = Colors.dim)
    mine.forEachIndexed { i, d ->
        Row(Modifier.background(block(if (i % 2 == 0) 6 else 3)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.title, fontSize = 15.sp, color = Colors.text)
                Text(d.kinds + (if (d.revision.isNotBlank()) " · ${d.revision}" else "") + (if (d.updatable) " · " + tr("updates itself") else ""),
                    fontSize = 12.sp, color = Colors.dim)
            }
            IconButton(enabled = i > 0, onClick = { dicts.move(d.folder, -1) }) { Icon(Icons.Default.KeyboardArrowUp, tr("Up")) }
            IconButton(enabled = i < mine.lastIndex, onClick = { dicts.move(d.folder, 1) }) { Icon(Icons.Default.KeyboardArrowDown, tr("Down")) }
            LookSwitch(d.enabled) { dicts.setEnabled(d.folder, it) }
            IconButton(onClick = { deleting = d }) { Icon(Icons.Default.Delete, tr("Delete")) }
        }
    }
    PeerDicts(dicts, library.settings)
    LookButton(enabled = !busy, onClick = { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }) {
        CapsText(if (busy) tr("Working…") else tr("Import %s dictionaries (.zip)", langName))
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val zips = withContext(Dispatchers.IO) { dicts.zipsIn(tree) }
            var n = 0
            val lines = dicts.import(zips, lang) { said = "${++n}/${zips.size}: $it" }
            said = tr("%1\$d of %2\$d imported.", lines.count { "imported" in it }, zips.size) + lines.filterNot { "imported" in it }.joinToString("") { "\n$it" }
            busy = false
        }
    }
    LookButton(enabled = !busy, onClick = { pickFolder.launch(null) }) { CapsText(tr("Import a folder of %s dictionaries", langName)) }
    if (Recommended.of(lang).isNotEmpty()) LookButton(enabled = !busy, onClick = {
        busy = true
        scope.launch { said = dicts.installRecommended(lang) { said = it }.joinToString("\n"); busy = false }
    }) { CapsText(tr("Download the recommended %s dictionaries", langName)) }
    if (all.any { it.updatable }) LookButton(enabled = !busy, onClick = {
        busy = true
        scope.launch { said = dicts.update { said = it }.ifEmpty { listOf(tr("Every dictionary is up to date.")) }.joinToString("\n"); busy = false }
    }) { CapsText(tr("Check dictionaries for updates")) }
    Text(tr("Dictionaries that can update themselves are checked weekly on Wi-Fi."), fontSize = 12.sp, color = Colors.dim)
    if (said.isNotEmpty()) Text(said, fontSize = 13.sp, color = Colors.dim)
    deleting?.let { d ->
        LookDialog(tr("Remove %s from all your devices?", d.title), { deleting = null }, body = { Text(tr("It is deleted on every device that syncs with this one. You can import it again later.")) },
            buttons = {
                Pill(tr("Cancel"), { deleting = null })
                Pill(tr("Remove"), { scope.launch(Dispatchers.IO) { DictFollow.removeEverywhere(dicts, d.folder) }; deleting = null }, primary = true)
            })
    }
}

var Settings.popupWidth: Int
    get() = prefs.getInt("popup_width", 460)
    set(value) = prefs.edit().putInt("popup_width", value).apply()
var Settings.popupHeight: Int
    get() = prefs.getInt("popup_height", 650)
    set(value) = prefs.edit().putInt("popup_height", value).apply()

@Composable
internal fun FrequencyStyleRow(settings: Settings) {
    StepRow(tr("Word frequency"), listOf(tr("Bar"), tr("By list")), { if (settings.frequencyStyle == "lists") 1 else 0 }) {
        settings.frequencyStyle = if (it == 0) "bar" else "lists"
    }
}

@Composable
internal fun PopupSize(settings: Settings) {
    var w by remember { mutableStateOf(settings.popupWidth.toString()) }
    var h by remember { mutableStateOf(settings.popupHeight.toString()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Max width"), fontSize = 14.sp)
        LookTextField(w, { v -> w = v.filter(Char::isDigit).take(4); w.toIntOrNull()?.takeIf { it >= 240 }?.let { settings.popupWidth = it } },
            singleLine = true, isError = (w.toIntOrNull() ?: 0) < 240, modifier = Modifier.width(80.dp))
        Text(tr("height"), fontSize = 14.sp)
        LookTextField(h, { v -> h = v.filter(Char::isDigit).take(4); h.toIntOrNull()?.takeIf { it >= 300 }?.let { settings.popupHeight = it } },
            singleLine = true, isError = (h.toIntOrNull() ?: 0) < 300, modifier = Modifier.width(80.dp))
        Text("dp", fontSize = 14.sp)
    }
    if ((w.toIntOrNull() ?: 0) < 240 || (h.toIntOrNull() ?: 0) < 300)
        Text(tr("At least 240 wide and 300 high; until then the popup keeps %1\$d × %2\$d.", settings.popupWidth, settings.popupHeight),
            fontSize = 13.sp, color = Colors.unknown)
}
