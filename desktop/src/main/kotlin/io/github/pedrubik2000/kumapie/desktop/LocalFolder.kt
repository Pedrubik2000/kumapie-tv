package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.swing.JFileChooser

private fun pickFolder(title: String): File? = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = title }
    .let { if (it.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) it.selectedFile else null }

internal suspend fun askFolder(title: String): File? =
    withContext(Dispatchers.IO) { runCatching { var f: File? = null; javax.swing.SwingUtilities.invokeAndWait { f = pickFolder(title) }; f }.getOrNull() }

internal suspend fun chooseFolder(settings: Settings): String? =
    askFolder("Choose your videos folder")?.let { LocalFiles.setFolder(settings, it); LocalFiles.refresh(settings); it.path }

@Composable
internal fun FolderRows(settings: Settings) {
    val scope = rememberCoroutineScope()
    val addons = remember { Addons(settings.addons, settings.prefs) }
    var folder by remember { mutableStateOf(LocalFiles.folder(settings)) }
    var fixing by remember { mutableStateOf<LocalFiles.Group?>(null) }
    LaunchedEffect(Unit) { LocalFiles.refresh(settings) }
    Choice("My folder", "Videos here and in its subfolders show up in your Library", folder ?: "Choose…") {
        scope.launch { chooseFolder(settings)?.let { folder = it } }
    }
    if (folder == null) return
    val groups = LocalFiles.groups
    Choice("Scan again", if (LocalFiles.scanning) "Looking at your files and matching them to AniList…" else "${groups.size} shows · ${groups.sumOf { it.eps.size }} files",
        if (LocalFiles.scanning) "…" else "Scan") { scope.launch { LocalFiles.refresh(settings, force = true) } }
    groups.forEach { g ->
        val match = LocalFiles.matches[g.key]
        Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Line(g.show + (g.season?.takeIf { it > 1 }?.let { " · Season $it" } ?: ""), Look.body.copy(fontSize = 15.sp))
                Line("${g.eps.size} episode${if (g.eps.size == 1) "" else "s"} · " + (match?.let { "AniList: ${it.name}" } ?: if (LocalFiles.scanning) "Matching…" else "No match yet"),
                    Look.mono.copy(color = if (match == null) Look.muted else Look.ink, fontSize = 12.sp))
            }
            Button("Fix match") { fixing = if (fixing == g) null else g }
        }
        if (fixing == g) FixMatch(settings, g) { found ->
            fixing = null
            found?.let { scope.launch { LocalFiles.fix(settings, addons, g.key, it) } }
        }
    }
}

@Composable
private fun FixMatch(settings: Settings, group: LocalFiles.Group, done: (Found?) -> Unit) {
    var text by remember { mutableStateOf(group.show) }
    var results by remember { mutableStateOf<List<Found>?>(null) }
    LaunchedEffect(text) {
        results = null
        delay(500)
        results = text.takeIf { it.isNotBlank() }?.let { LocalFiles.search(settings, it) }.orEmpty()
    }
    Column(Modifier.fillMaxWidth().background(block(3)).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(text, { text = it }, Modifier.fillMaxWidth().background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
            textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent))
        val list = results
        when {
            list == null -> Caps("Searching AniList…")
            list.isEmpty() -> Caps("Nothing found")
            else -> list.take(8).forEach { f ->
                Line(f.shownName + f.year.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty(), Look.body.copy(fontSize = 14.sp), Modifier.fillMaxWidth().clicks { done(f) }.background(block(6)).padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        Button("Cancel") { done(null) }
    }
}
