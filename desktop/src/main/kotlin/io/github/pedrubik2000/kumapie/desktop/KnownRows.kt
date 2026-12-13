package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.width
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
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.Jiten
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.io.File

private fun pickList(): File? {
    val dialog = FileDialog(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? java.awt.Frame, "Known words (.csv, .txt)", FileDialog.LOAD)
    dialog.isVisible = true
    return dialog.files.firstOrNull()
}

@Composable
fun KnownWordsRows(settings: Settings) {
    val scope = rememberCoroutineScope()
    var imported by remember { mutableStateOf(KnownSources.imported.size) }
    var ankiOn by remember { mutableStateOf(settings.prefs.getBoolean(KnownSources.ANKI_ON, false)) }
    var ankiCount by remember { mutableStateOf(KnownSources.anki.size) }
    var said by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val lang = Lang.JAPANESE
    fun readAnki() {
        busy = true
        said = "Reading Anki…"
        scope.launch {
            said = runCatching { withContext(Dispatchers.IO) { KnownSources.readAnki(settings) } }
                .fold({ ankiCount = it; "" }, { it.message.orEmpty() })
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (ankiOn && KnownSources.ankiAge() > DAY) readAnki() }
    var choice by remember { mutableStateOf(KnownSources.jitenChoice(settings)) }
    var jitenBusy by remember { mutableStateOf(false) }
    var jitenSaid by remember { mutableStateOf("") }
    fun follow() {
        jitenBusy = true
        scope.launch {
            withContext(Dispatchers.IO) { KnownSources.followJiten(settings) }
            jitenSaid = KnownSources.jitenProblem
            jitenBusy = false
        }
    }
    fun choose(c: Pair<Int, Set<String>>?) { KnownSources.chooseJiten(settings, c); choice = c; follow() }
    LaunchedEffect(Unit) { follow() }

    Choice("Jiten frequency list", "Words up to a rank count as known; the same choice as on the tablet",
        choice?.let { (top, _) -> if (jitenBusy) "Downloading…" else "Top $top · ${KnownSources.jiten.size} words" } ?: "Off") {
        if (!jitenBusy) choose(if (choice == null) Jiten.TOPS[2] to Jiten.SETS.keys else null)
    }
    choice?.let { (top, sets) ->
        Row(Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Jiten.TOPS.forEach { Chip("Top $it", it == top) { if (!jitenBusy) choose(it to sets) } }
            Jiten.SETS.forEach { (key, label) -> Chip(label, key in sets) { if (!jitenBusy) choose(top to if (key in sets) sets - key else sets + key) } }
        }
    }
    if (jitenSaid.isNotEmpty()) Line(jitenSaid, Look.mono, Modifier.padding(top = 4.dp), maxLines = 2)

    Choice("Known words list", "A Jiten known-words export: .csv, or one word per line", if (imported > 0) "$imported words  ›" else "Choose a file  ›") {
        pickList()?.let { f -> said = runCatching { imported = KnownSources.importFile(f); "" }.getOrElse { "Couldn't read that file: ${it.message}" } }
    }
    if (imported > 0) Choice("Remove the known words list", "Its words go back to unknown", "Remove") { KnownSources.clearImported(); imported = 0 }
    if (CardsTo.anki) Line("Cards go to Anki, so the ${CardsTo.deck} deck counts by itself.", Look.mono, Modifier.padding(start = 20.dp, top = 4.dp))
    else Choice("Count words from Anki", "Reads decks from Anki on this PC through AnkiConnect; Anki must be running",
        if (!ankiOn) "Off" else if (ankiCount > 0) "On · $ankiCount words" else "On") {
        ankiOn = !ankiOn
        settings.prefs.edit().putBoolean(KnownSources.ANKI_ON, ankiOn).apply()
        if (ankiOn) readAnki() else { KnownSources.clearAnki(); ankiCount = 0; said = "" }
    }
    if (ankiOn && !CardsTo.anki) {
        var decks by remember { mutableStateOf(settings.ankiDecks(lang).joinToString(", ")) }
        fun save() = decks.split(',').map(String::trim).filter(String::isNotEmpty).let { if (it.isNotEmpty() && it != settings.ankiDecks(lang)) settings.setAnkiDecks(lang, it) }
        Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Line("Anki decks", Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
            BasicTextField(decks, { decks = it },
                Modifier.width(320.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp).onFocusChanged { if (!it.isFocused) save() },
                textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent))
        }
        if (!busy) Choice("Read Anki again", "Reviewed cards only; also re-read once a day when you open this page", "Read  ›") { save(); readAnki() }
    }
    if (said.isNotEmpty()) Line(said, Look.mono, Modifier.padding(top = 4.dp), maxLines = 2)
}

private const val DAY = 24 * 60 * 60_000L
