package io.github.pedrubik2000.kumapie.mobile.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.local.VideoFolder
import io.github.pedrubik2000.kumapie.mobile.local.VideoNames.Group
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun FolderRow(folder: VideoFolder) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) folder.choose(uri)
    }
    val tree = folder.tree
    val name = tree?.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
    OpenRow(tr("My folder"), name?.ifBlank { tree.authority.orEmpty() } ?: tr("Choose…")) { picker.launch(tree) }
    Text(tr("Videos here and in its subfolders show up in your Library"), color = Colors.dim)
    if (folder.failed) Text(tr("Can't read this folder. Choose it again."), color = Colors.text)
    if (tree != null) Row {
        TextButton(onClick = folder::rescan) { Text(tr("Scan again")) }
        TextButton(onClick = { folder.choose(null) }) { Text(tr("Remove")) }
    }
}

@Composable
internal fun FolderTabs(folder: Boolean, edge: Dp, select: (Boolean) -> Unit) {
    Row(Modifier.padding(horizontal = edge)) {
        listOf(false, true).forEach { local ->
            TextButton(onClick = { select(local) }) {
                Text(if (local) tr("My folder") else tr("AniList"), color = if (folder == local) Colors.accent else Colors.dim)
            }
        }
    }
}

@Composable
internal fun FolderTitles(folder: VideoFolder, edge: Dp, open: (Found) -> Unit, watch: (Map<String, String>) -> Unit) {
    var expanded by remember { mutableStateOf<String?>(null) }
    var fixing by remember { mutableStateOf<Group?>(null) }
    fixing?.let { group -> FixFolderMatch(folder, group) { fixing = null } }
    LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(horizontal = edge), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            when {
                folder.failed -> Text(tr("Can't read this folder. Choose it again."), color = Colors.text)
                folder.scanning -> Text(tr("Matching…"), color = Colors.dim)
                folder.groups.isEmpty() -> Text(tr("No videos found"), color = Colors.dim)
            }
            TextButton(onClick = folder::rescan) { Text(tr("Scan again")) }
        }
        folder.groups.forEach { group ->
            val match = folder.matches[group.key]
            val showing = expanded == group.key
            item(group.key) {
                val count = if (group.eps.size == 1) tr("1 episode") else tr("%d episodes", group.eps.size)
                OpenRow(match?.name ?: group.query, count + " · " + (if (match == null) tr("No match yet") else group.query)) {
                    expanded = if (showing) null else group.key
                }
            }
            if (showing) {
                item {
                    Row {
                        if (match != null) TextButton(onClick = { open(match) }) { Text(tr("Title page")) }
                        TextButton(onClick = { fixing = group }) { Text(tr("Fix match")) }
                    }
                }
                items(group.eps) { ep ->
                    OpenRow(tr("Episode %1\$d", ep.number), ep.file.name) { watch(group.play(ep, match)) }
                }
            }
        }
    }
}

@Composable
private fun FixFolderMatch(folder: VideoFolder, group: Group, close: () -> Unit) {
    var text by remember { mutableStateOf(group.query) }
    var results by remember { mutableStateOf<List<Found>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(text) {
        results = null
        delay(500)
        results = text.takeIf { it.isNotBlank() }?.let { folder.search(it) }.orEmpty()
    }
    AlertDialog(onDismissRequest = close, containerColor = Colors.background, shape = androidx.compose.ui.graphics.RectangleShape,
        title = { Text(tr("Fix match"), color = Colors.text) },
        text = {
            Column {
                LookTextField(text, { text = it }, placeholder = tr("Search"), singleLine = true, modifier = Modifier.fillMaxWidth())
                if (results.isNullOrEmpty()) Text(if (results == null) tr("Matching…") else tr("No match yet"), color = Colors.dim)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results.orEmpty()) { f -> OpenRow(f.name, f.year) { scope.launch { folder.fix(group.key, f) }; close() } }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(tr("Cancel")) } })
}
