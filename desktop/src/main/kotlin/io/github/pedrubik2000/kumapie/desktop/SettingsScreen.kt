package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.SKIP_BOTH
import io.github.pedrubik2000.kumapie.data.SKIP_OFF
import io.github.pedrubik2000.kumapie.data.SKIP_OPENING
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.CardFrequency
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import io.github.pedrubik2000.kumapie.ui.block

@Composable
fun SettingsScreen() {
    val settings = remember { Settings(android.content.Context()) }
    var subtitles by remember { mutableStateOf(settings.subtitles) }
    var skip by remember { mutableStateOf(settings.skipSongs) }
    var deleteWatched by remember { mutableStateOf(settings.prefs.getBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, true)) }
    val cards by androidx.compose.runtime.produceState<Int?>(null) { value = withContext(Dispatchers.IO) { runCatching { Store.own.counts().cards }.getOrNull() } }
    var page by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 36.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Line("Settings", Look.mincho(26.sp))
        if (page != null) return@Column Column(Modifier.widthIn(max = 900.dp)) {
            when (page) {
                "style" -> SubtitleStylePage(settings) { page = null }
                "dicts" -> DictionariesPage { page = null }
                else -> WordColouringPage(settings) { page = null }
            }
        }
        Section("Subtitles") {
            SubtitleStyleLinkRow(settings) { page = "style" }
            WordColouringLinkRow(settings) { page = "colours" }
        }
        Section("Dictionaries") { DictionariesLinkRow { page = "dicts" } }
        Section("Hachidori") {
            Choice("Hachidori popup when I tap a word", Hd.problem ?: when { !Hd.ready -> "Starting…"; Hd.on -> "Yomitan's popup, same settings as the tablet"; else -> "Off: kumapie's own popup" },
                if (Hd.on) "On" else "Off", Hd::flip.takeIf { Hd.ready })
        }
        Section("Watching") {
            Choice("No spoilers", "Blur pictures of episodes you haven't watched", if (NoSpoilers.on) "On" else "Off", NoSpoilers::flip)
            Choice("Subtitles", "Click to cycle", subtitles.label(Lang.JAPANESE)) { subtitles = subtitles.next(); settings.subtitles = subtitles }
            Choice("Skip songs", "Openings and endings", skip.replaceFirstChar(Char::uppercase)) {
                skip = when (skip) { SKIP_OFF -> SKIP_OPENING; SKIP_OPENING -> SKIP_BOTH; else -> SKIP_OFF }; settings.skipSongs = skip
            }
        }
        Section("Storage") {
            Choice("Delete watched episodes a day after", "Saved episodes you finished", if (deleteWatched) "On" else "Off") {
                deleteWatched = !deleteWatched; settings.prefs.edit().putBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, deleteWatched).apply()
            }
        }
        Section("Accounts") {
            Field("AniList user name", settings.anilist) { settings.anilist = it }
            Field("TMDB key", settings.tmdbKey, mask = true) { settings.tmdbKey = it }
        }
        Section("Sync with the tablet") {
            SyncRows()
            HubRows()
            Choice("Keep syncing when kumapie is closed", "Closing keeps kumapie in the tray (Open / Quit) and it starts with Windows", if (Background.on) "On" else "Off", Background::flip)
        }
        Section("Review") { ReviewRows(settings) }
        Section("Cards") {
            Choice("Store", "Where your cards are kept", Store.dbFile.path, null)
            Choice("Cards", "In your reviews", cards?.toString() ?: "…", null)
        }
    }
}

@Composable
private fun HubRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var asked by remember { mutableStateOf(PcHub.asked()) }
    var open by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(PcHub.on) {
        open = withContext(Dispatchers.IO) { Firewall.allowed() }
        while (PcHub.on) { asked = PcHub.asked(); kotlinx.coroutines.delay(2_000) }
    }
    Choice("This PC is the main hub", if (PcHub.on) "Other devices sync through this PC: pair them with ${PcHub.addresses.joinToString(" or ")}"
        else "Off: this PC syncs through the tablet", if (PcHub.on) "On" else "Off") { if (PcHub.on) PcHub.turnOff() else PcHub.turnOn() }
    if (PcHub.on) {
        if (open == false) Choice("Windows firewall", "Other devices can't reach this PC yet. Windows asks for permission once; the Wi-Fi must be a Private network.", "Allow") {
            Firewall.allow()
            scope.launch { repeat(40) { kotlinx.coroutines.delay(1_500); if (withContext(Dispatchers.IO) { Firewall.allowed() }) { open = true; return@launch } } }
        }
        asked.forEach { a ->
            Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Line("${a.device} wants to sync (code ${a.code})", Look.body.copy(fontSize = 15.sp), Modifier.weight(1f))
                Button("Allow", primary = true) { PcHub.allow(a.device); asked = PcHub.asked() }
                Button("Refuse") { PcHub.deny(a.device); asked = PcHub.asked() }
            }
        }
    }
}

@Composable
private fun SyncRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var address by remember { mutableStateOf(PcSync.peer.hub().takeUnless { it == kumahub.srs.PeerSync.DEFAULT_HUB }.orEmpty()) }
    var finding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Line(PcSync.status, Look.body.copy(fontSize = 15.sp))
        Line("Your cards stay on each device; reviews, known words and progress sync. The tablet must have kumapie open or its sync switch on.",
            Look.body.copy(color = Look.muted, fontSize = 12.sp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(address, { address = it }, Modifier.widthIn(min = 260.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = Look.mono.copy(color = Look.ink, fontSize = 13.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
                decorationBox = { inner -> androidx.compose.foundation.layout.Box { if (address.isEmpty()) Line("Tablet address, e.g. 192.168.0.154", Look.mono.copy(fontSize = 13.sp)); inner() } })
            Button(if (finding) "Looking…" else "Find") {
                if (!finding) { finding = true; scope.launch { PcSync.find()?.let { address = it }; finding = false } }
            }
            val same = PcSync.peer.paired() && address.trim().let { if (':' in it) it else "$it:${kumahub.srs.HubScan.PORT}" } == PcSync.peer.hub()
            if (!same) Button(if (PcSync.peer.paired()) "Pair with this address" else "Pair", primary = !PcSync.peer.paired()) { if (address.isNotBlank()) PcSync.pair(address) }
            if (PcSync.peer.paired()) Button(if (PcSync.busy) "Syncing…" else "Sync now", primary = true) { if (!PcSync.busy) PcSync.syncNow() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewRows(settings: Settings) {
    val prefs = settings.prefs
    val limits = remember { SettingsSync.limits(prefs) }
    val digits = { v: String -> v.filter(Char::isDigit).take(4) }
    Field("New cards a day", limits.newPerDay.toString(), filter = digits, width = 96.dp) { it.toIntOrNull()?.let { n -> prefs.edit().putInt(SettingsSync.NEW_PER_DAY, n).apply() } }
    Field("Reviews a day", limits.maxPerDay.toString(), filter = digits, width = 96.dp) { it.toIntOrNull()?.let { n -> prefs.edit().putInt(SettingsSync.MAX_PER_DAY, n).apply() } }
    Line("Counted across all your devices.", Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, bottom = 6.dp))
    val dicts by PcDicts.yomitan.all.collectAsState()
    var order by remember { mutableStateOf(CardFrequency.order(prefs)) }
    val choices = listOf(CardFrequency.FOLLOW to "Follow Hachidori", "harmonic" to "Harmonic mean", "average" to "Average rank") +
        dicts.filter { it.enabled && it.freq > 0 }.map { "dict:${it.title}" to it.title } + listOf(CardFrequency.MINED to "Oldest mined first")
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Line("New cards order", Look.body.copy(fontSize = 16.sp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (value, label) -> Chip(label, order == value) { order = value; prefs.edit().putString(SettingsSync.NEW_ORDER, value).apply() } }
        }
        Line("Words without a frequency come last.", Look.body.copy(color = Look.muted, fontSize = 12.sp))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(Modifier.widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Caps(title, Modifier.padding(bottom = 8.dp), size = 12.sp)
    content()
}

@Composable
internal fun Choice(label: String, hint: String, value: String, onClick: (() -> Unit)?) =
    Row(Modifier.fillMaxWidth().background(block(6)).then(if (onClick != null) Modifier.clicks(onClick) else Modifier).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Line(label, Look.body.copy(fontSize = 16.sp))
            Line(hint, Look.body.copy(color = Look.muted, fontSize = 12.sp))
        }
        Line(value, Look.mono.copy(color = if (onClick != null) Look.accent else Look.muted, fontSize = 13.sp))
    }

@Composable
private fun Field(label: String, initial: String, mask: Boolean = false, filter: (String) -> String = { it }, width: androidx.compose.ui.unit.Dp = 320.dp, save: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(label, Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
        BasicTextField(text, { text = filter(it); save(text) }, Modifier.widthIn(min = width).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp),
            textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
            visualTransformation = if (mask) PasswordVisualTransformation() else VisualTransformation.None)
    }
}
