package io.github.pedrubik2000.kumapie.mobile.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.KnownWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun parseKnownWords(lines: Sequence<String>): Set<String> = lines.map { it.removePrefix("\uFEFF").split(',', '\t') }
    .filterNot { it.size > 1 && it.last().trim().toIntOrNull() == null }
    .map { it.first().trim().trim('"') }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()

internal fun replaceKnownFile(file: File, words: Set<String>) {
    require(words.isNotEmpty()) { tr("No words found in that file.") }
    val temp = File.createTempFile("known", ".tmp", file.parentFile)
    try {
        temp.bufferedWriter().use { out -> words.forEach { out.appendLine(it) } }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } finally {
        temp.delete()
    }
}

@Composable
internal fun KnownWordFile(known: KnownWords, onChanged: () -> Unit) {
    val file = remember(known) { File(known.context.filesDir, "known-${known.lang.code}/imported/file.txt") }
    val scope = rememberCoroutineScope()
    var count by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(file) {
        runCatching { withContext(Dispatchers.IO) { if (file.exists()) file.useLines { it.count() } else 0 } }
            .onSuccess { count = it }.onFailure { error = tr("Couldn't read that file: %s", it.message) }
        busy = false
    }
    fun update(uri: Uri?) {
        busy = true
        error = ""
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val words = if (uri == null) {
                        Files.deleteIfExists(file.toPath())
                        emptySet()
                    } else {
                        val stream = requireNotNull(known.context.contentResolver.openInputStream(uri))
                        stream.bufferedReader().useLines(::parseKnownWords).also { replaceKnownFile(file, it) }
                    }
                    known.reloadLists()
                    words.size
                }
            }.onSuccess { count = it; onChanged() }.onFailure { error = tr("Couldn't read that file: %s", it.message) }
            busy = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) update(uri)
    }
    OpenRow(tr("Known words list"), tr("A Jiten known-words export: .csv, or one word per line"), !busy) {
        picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
    }
    if (count > 0) OpenRow(tr("Remove the known words list"), tr("%d words imported as known.", count), !busy) { update(null) }
    if (error.isNotEmpty()) Text(error)
}
