package io.github.pedrubik2000.kumapie.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardFrequency
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries

@Composable
internal fun ReviewLimitsRows(settings: Settings) {
    val prefs = settings.prefs
    DayLimit(settings, tr("New cards a day"), SettingsSync.NEW_PER_DAY) { SettingsSync.limits(prefs).newPerDay }
    DayLimit(settings, tr("Reviews a day"), SettingsSync.MAX_PER_DAY) { SettingsSync.limits(prefs).maxPerDay }
    SetNote(tr("Counted across all your devices."))
    val context = LocalContext.current
    val dictionaries by remember { YomitanDictionaries.get(context.applicationContext) }.all.collectAsState()
    val order = syncedValue(prefs, SettingsSync.NEW_ORDER) { CardFrequency.order(prefs) }
    val choices = listOf(CardFrequency.FOLLOW to tr("Follow Hachidori"), "harmonic" to tr("Harmonic mean"), "average" to tr("Average rank")) +
        dictionaries.filter { it.enabled && it.freq > 0 }.map { "dict:${it.title}" to it.title } + (CardFrequency.MINED to tr("Oldest mined first"))
    val index = choices.indexOfFirst { it.first == order }
    StepperRow(tr("New cards order"), tr("Words without a frequency come last."), choices.getOrNull(index)?.second ?: order.removePrefix("dict:")) {
        val next = choices[(index.coerceAtLeast(0) + it).mod(choices.size)].first
        prefs.edit().putString(SettingsSync.NEW_ORDER, next).apply()
    }
}

@Composable
private fun <T> syncedValue(prefs: SharedPreferences, key: String, read: () -> T): T {
    var value by remember(prefs, key) { mutableStateOf(read()) }
    DisposableEffect(prefs, key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed -> if (key == changed) value = read() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

@Composable
private fun DayLimit(settings: Settings, label: String, key: String, read: () -> Int) {
    val saved = syncedValue(settings.prefs, key, read).toString()
    var draft by remember(saved) { mutableStateOf(saved) }
    TextRow(label, saved, draft, { draft = it.filter(Char::isDigit).take(4) }, tr("Save")) {
        draft.toIntOrNull()?.let {
            settings.prefs.edit().putInt(key, it).apply()
        }
        draft = saved
    }
}

@Composable
internal fun AnkiKnownRows(settings: Settings) {
    val days = syncedValue(settings.prefs, "anki_known_days") { settings.ankiKnownDays }
    StepperRow(tr("Anki on your other devices"), tr("A word is known when its card's interval is at least:"), tr("%d days", days)) {
        val choices = AnkiSource.DAY_CHOICES
        settings.ankiKnownDays = choices[(choices.indexOf(days) + it).mod(choices.size)]
    }
    val lang = Lang.JAPANESE
    val decks = syncedValue(settings.prefs, "anki_decks_${lang.code}") { settings.ankiDecks(lang) }
    val addRow = remember { FocusRequester() }
    decks.forEach { deck ->
        if (decks.size > 1) ConfirmRow(deck, tr("Anki decks"), tr("Remove"), tr("Remove this deck?"), tr("Yes, remove")) {
            runCatching { addRow.requestFocus() }
            settings.setAnkiDecks(lang, decks - deck)
        } else SetRow(deck, tr("Anki decks")) {}
    }
    var draft by remember(decks) { mutableStateOf("") }
    TextRow(tr("Add a deck"), tr("One deck name, as in Anki"), draft, { draft = it }, tr("Save"), Modifier.focusRequester(addRow)) {
        val name = draft.trim()
        if (name.isNotEmpty() && name !in decks) settings.setAnkiDecks(lang, decks + name)
        draft = ""
    }
    SetNote(tr("Turn on Anki on a phone, tablet or PC: its known words arrive here when it syncs."))
}

@Composable
internal fun KnownFileRow(settings: Settings) {
    var phone by remember { mutableStateOf(false) }
    val shown = remember { BringIntoViewRequester() }
    ActionRow(tr("Known words list"), tr("From your phone, with a QR code"), if (phone) tr("Hide the QR code") else tr("Show QR code")) { phone = !phone }
    if (phone) Column(Modifier.bringIntoViewRequester(shown)) {
        PhonePage(settings, SetupPart.WORDS, heading = false)
        LaunchedEffect(Unit) { shown.bringIntoView() }
    }
}
