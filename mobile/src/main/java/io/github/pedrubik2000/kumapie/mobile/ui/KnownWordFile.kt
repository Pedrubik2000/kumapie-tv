package io.github.pedrubik2000.kumapie.mobile.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ImportedSources
import io.github.pedrubik2000.kumapie.lang.KnownWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun parseKnownWords(lines: Sequence<String>): Set<String> = lines.map { it.removePrefix("\uFEFF").split(',', '\t') }
    .filterNot { it.size > 1 && it.last().trim().toIntOrNull() == null }
    .map { it.first().trim().trim('"') }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()

@Composable
internal fun KnownWordFile(known: KnownWords, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var count by remember { mutableStateOf(known.importedWords.size) }
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun update(uri: Uri?) {
        busy = true
        error = ""
        sure = false
        replacing = false
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val words = uri?.let {
                        val stream = requireNotNull(known.context.contentResolver.openInputStream(it))
                        stream.bufferedReader().useLines(::parseKnownWords).also { w -> require(w.isNotEmpty()) { tr("No words found in that file.") } }
                    }.orEmpty()
                    known.setImported(ImportedSources.LEGACY, words)
                    known.importedWords.size
                }
            }.onSuccess { count = it; onChanged() }.onFailure { error = tr("Couldn't read that file: %s", it.message) }
            busy = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) update(uri)
    }
    fun choose() = picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
    OpenRow(tr("Known words list"), tr("A Jiten known-words export: .csv, or one word per line"), !busy) {
        if (count > 0) replacing = true else choose()
    }
    if (replacing) OpenRow(tr("Replace the %d imported words on every synced device?", count), tr("Yes, choose a file"), !busy) {
        replacing = false
        choose()
    }
    if (count > 0 && !sure) OpenRow(tr("Remove the known words list"), tr("%d words imported as known.", count), !busy) { sure = true }
    if (sure) OpenRow(tr("Remove %d imported words on every synced device?", count), tr("Yes, remove"), !busy) { update(null) }
    if (error.isNotEmpty()) Text(error)
}
