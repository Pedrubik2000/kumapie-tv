package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import io.github.pedrubik2000.kumapie.data.AnkiSource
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
    val dialog = FileDialog(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? java.awt.Frame, tr("Known words (.csv, .txt)"), FileDialog.LOAD)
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
        said = tr("Reading Anki…")
        scope.launch {
            said = runCatching { withContext(Dispatchers.IO) { KnownSources.readAnki(settings, extra = CardsTo.deck.takeIf { CardsTo.anki }) } }
                .fold({ ankiCount = it; "" }, { it.message.orEmpty() })
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (ankiOn && KnownSources.ankiAge() > DAY) readAnki() }
    Choice(tr("Known words list"), tr("A Jiten known-words export: .csv, or one word per line"), if (imported > 0) tr("%d words  ›", imported) else tr("Choose a file  ›")) {
        pickList()?.let { f -> said = runCatching { imported = KnownSources.importFile(f); "" }.getOrElse { tr("Couldn't read that file: %s", it.message) } }
    }
    if (imported > 0) Choice(tr("Remove the known words list"), tr("Its words go back to unknown"), tr("Remove")) { KnownSources.clearImported(); imported = 0 }
    if (CardsTo.anki) Line(tr("Cards go to Anki, so the %s deck counts by itself.", CardsTo.deck), Look.mono, Modifier.padding(start = 20.dp, top = 4.dp))
    else Choice(tr("Count words from Anki"), tr("Reads decks from Anki on this PC through AnkiConnect; Anki must be running"),
        if (!ankiOn) tr("Off") else if (ankiCount > 0) tr("On · %d words", ankiCount) else tr("On")) {
        ankiOn = !ankiOn
        settings.prefs.edit().putBoolean(KnownSources.ANKI_ON, ankiOn).apply()
        if (ankiOn) readAnki() else { KnownSources.clearAnki(); ankiCount = 0; said = "" }
    }
    if (ankiOn || CardsTo.anki) {
        var decks by remember { mutableStateOf(settings.ankiDecks(lang).joinToString(", ")) }
        fun save() = decks.split(',').map(String::trim).filter(String::isNotEmpty).let { if (it.isNotEmpty() && it != settings.ankiDecks(lang)) settings.setAnkiDecks(lang, it) }
        if (!CardsTo.anki) Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(tr("Anki decks"), Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
            BasicTextField(decks, { decks = it },
                Modifier.width(320.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp).onFocusChanged { if (!it.isFocused) save() },
                textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent))
        }
        var refresh by remember { mutableStateOf(0) }
        AnkiFields(settings, lang, busy, refresh) { readAnki() }
        if (!busy) Choice(tr("Read Anki again"), tr("Also re-read once a day when you open this page"), tr("Read  ›")) {
            if (!CardsTo.anki) save()
            refresh++
            readAnki()
        }
        var days by remember { mutableStateOf(settings.ankiKnownDays) }
        Line(tr("A word is known when its card's interval is at least:"), Look.mono, Modifier.padding(start = 20.dp, top = 4.dp))
        Row(Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            AnkiSource.DAY_CHOICES.forEach { d -> Chip(tr("%d days", d), d == days) { if (!busy && d != days) { settings.ankiKnownDays = d; days = d; readAnki() } } }
        }
    }
    if (said.isNotEmpty()) Line(said, Look.mono, Modifier.padding(top = 4.dp), maxLines = 2)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnkiFields(settings: Settings, lang: Lang, busy: Boolean, refresh: Int, reread: () -> Unit) {
    var types by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var type by remember { mutableStateOf("") }
    var word by remember { mutableStateOf(settings.ankiWordField(lang)) }
    var reading by remember { mutableStateOf(settings.ankiReadingField(lang)) }
    var problem by remember { mutableStateOf("") }
    LaunchedEffect(refresh) {
        runCatching { withContext(Dispatchers.IO) { KnownSources.ankiFields() } }
            .onSuccess { types = it; if (type !in it) type = ""; problem = "" }
            .onFailure { problem = it.message.orEmpty() }
    }
    if (problem.isNotEmpty()) Line(problem, Look.mono, Modifier.padding(start = 20.dp), maxLines = 2)
    if (types.isEmpty()) return
    val fields = types[type] ?: types.values.flatten()
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Line(tr("Note type (to list its fields)"), Look.body)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(tr("All"), type.isEmpty()) { type = "" }
            types.keys.forEach { name -> Chip(name, type == name) { type = name } }
        }
        AnkiField(tr("Word field"), fields, word, busy) {
            word = it
            settings.setAnkiWordField(lang, it)
            reread()
        }
        AnkiField(tr("Reading field"), fields, reading, busy) {
            reading = it
            settings.setAnkiReadingField(lang, it)
            reread()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnkiField(label: String, fields: List<String>, selected: String, busy: Boolean, choose: (String) -> Unit) {
    Line(label, Look.body)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (fields + selected).distinct().forEach { field ->
            Chip(field, field == selected) { if (!busy && field != selected) choose(field) }
        }
    }
}

@Composable
fun JitenRows(settings: Settings) {
    val scope = rememberCoroutineScope()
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

    Choice(tr("Jiten frequency list"), tr("Words up to a rank count as known; the same choice as on the tablet"),
        choice?.let { (top, _) -> if (jitenBusy) tr("Downloading…") else tr("Top %1\$d · %2\$d words", top, KnownSources.jiten.size) } ?: tr("Off")) {
        if (!jitenBusy) choose(if (choice == null) Jiten.TOPS[2] to Jiten.SETS.keys else null)
    }
    choice?.let { (top, sets) ->
        Row(Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Jiten.TOPS.forEach { Chip(tr("Top %d", it), it == top) { if (!jitenBusy) choose(it to sets) } }
            Jiten.SETS.forEach { (key, label) -> Chip(label, key in sets) { if (!jitenBusy) choose(top to if (key in sets) sets - key else sets + key) } }
        }
    }
    if (jitenSaid.isNotEmpty()) Line(jitenSaid, Look.mono, Modifier.padding(top = 4.dp), maxLines = 2)
}

private const val DAY = 24 * 60 * 60_000L
