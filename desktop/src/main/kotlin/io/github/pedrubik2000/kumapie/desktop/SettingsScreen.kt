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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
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

internal val SECTIONS = listOf(
    "anilist" to "AniList", "rd" to "Real-Debrid (optional)", "folder" to "My folder", "jimaku" to "Japanese subtitles", "review" to "Review", "dicts" to "Dictionaries",
    "watching" to "Watching", "hachidori" to "Hachidori", "device" to "You & this device", "storage" to "Storage & updates",
)

@Composable
fun SettingsScreen(start: String = SECTIONS.first().first) {
    val settings = remember { Settings(android.content.Context()) }
    var open by remember { mutableStateOf(start) }
    var page by remember { mutableStateOf<String?>(null) }
    var changed by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Line("Settings", Look.mincho(26.sp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                val summaries = androidx.compose.runtime.key(changed) { summaries(settings) }
                SECTIONS.forEach { (key, title) ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 3.dp).background(block(6))
                        .drawBehind { if (key == open) drawRect(Look.accent, size = size.copy(width = 3.dp.toPx())) }
                        .clicks { open = key; page = null }.padding(horizontal = 14.dp, vertical = 14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Line(title, Look.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                            summaries[key]?.takeIf { it.isNotEmpty() }?.let { Line(it, Look.mono.copy(color = Look.muted, fontSize = 11.sp)) }
                        }
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).widthIn(max = 760.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when (page) {
                    "style" -> SubtitleStylePage(settings) { page = null }
                    "dicts" -> DictionariesPage { page = null }
                    "colours" -> WordColouringPage(settings) { page = null }
                    else -> SectionContent(settings, open, { changed++ }) { page = it }
                }
            }
        }
    }
}

@Composable
private fun summaries(settings: Settings): Map<String, String> {
    val dicts by PcDicts.yomitan.all.collectAsState()
    val limits = SettingsSync.limits(settings.prefs)
    return mapOf(
        "anilist" to if (settings.anilistToken.isEmpty()) "Not logged in" else settings.anilist.ifEmpty { "Logged in" },
        "rd" to if (settings.rdToken.isEmpty()) "Torrents only" else "Logged in",
        "folder" to (LocalFiles.folder(settings)?.let { java.io.File(it).name } ?: "Not set"),
        "jimaku" to if (settings.jimakuKey.isEmpty()) "No Jimaku key" else "Jimaku key saved",
        "review" to if (CardsTo.anki) "Cards go to Anki · ${CardsTo.deck}" else "${limits.newPerDay} new · ${limits.maxPerDay} reviews a day",
        "dicts" to "Japanese ${dicts.count { it.enabled }}",
        "watching" to if (NoSpoilers.on) "No spoilers on" else "No spoilers off",
        "hachidori" to if (Hd.on) "On" else "Off",
        "device" to if (PcHub.on) "Main hub" else if (PcSync.peer.paired()) "Syncs with the tablet" else "Not paired",
        "storage" to "version ${System.getProperty("jpackage.app-version") ?: "dev"}",
    )
}

@Composable
private fun SectionContent(settings: Settings, key: String, changed: () -> Unit, openPage: (String) -> Unit) {
    when (key) {
        "anilist" -> {
            AniListRows(settings)
            if (settings.anilistToken.isEmpty()) Field("AniList user name (to see a public list)", settings.anilist) { settings.anilist = it }
        }
        "rd" -> RdRows(settings)
        "folder" -> FolderRows(settings)
        "jimaku" -> JimakuRows(settings, onChange = changed)
        "review" -> {
            CardsToRows()
            if (CardsTo.anki) return
            ReviewRows(settings)
            val cards by androidx.compose.runtime.produceState<Int?>(null) { value = withContext(Dispatchers.IO) { runCatching { Store.own.counts().cards }.getOrNull() } }
            Choice("Cards", "In your reviews", cards?.toString() ?: "…", null)
            Choice("Store", "Where your cards are kept", Store.dbFile.path, null)
        }
        "dicts" -> DictionariesLinkRow { openPage("dicts") }
        "watching" -> {
            var subtitles by remember { mutableStateOf(settings.subtitles) }
            var skip by remember { mutableStateOf(settings.skipSongs) }
            Choice("No spoilers", "Blur pictures of episodes you haven't watched", if (NoSpoilers.on) "On" else "Off", NoSpoilers::flip)
            Choice("Subtitles", "Click to cycle", subtitles.label(Lang.JAPANESE)) { subtitles = subtitles.next(); settings.subtitles = subtitles }
            Choice("Skip songs", "Openings and endings", skip.replaceFirstChar(Char::uppercase)) {
                skip = when (skip) { SKIP_OFF -> SKIP_OPENING; SKIP_OPENING -> SKIP_BOTH; else -> SKIP_OFF }; settings.skipSongs = skip
            }
            SubtitleStyleLinkRow(settings) { openPage("style") }
            WordColouringLinkRow(settings) { openPage("colours") }
            var torrents by remember { mutableStateOf(settings.torrents) }
            Choice("Torrents", "Stream torrents without Real-Debrid", if (torrents) "On" else "Off") { torrents = !torrents; settings.streamTorrents(torrents) }
            var characters by remember { mutableStateOf(settings.seriesCharacters) }
            Choice("Characters of each series", "Faces and names, made when it first opens", if (characters) "On" else "Off") {
                characters = !characters; settings.seriesCharacters = characters; PcCharacters.prune(settings)
            }
            Field("TMDB key", settings.tmdbKey, mask = true) { settings.tmdbKey = it }
        }
        "hachidori" -> {
            Choice("Hachidori popup when I tap a word", Hd.problem ?: when { !Hd.ready -> "Starting…"; Hd.on -> "Yomitan's popup, same settings as the tablet"; else -> "Off: kumapie's own popup" },
                if (Hd.on) "On" else "Off", Hd::flip.takeIf { Hd.ready })
            if (Hd.on && Hd.ready) Choice("Hachidori settings", "Popup look, scanning, audio and Anki, in their own window", "Open", Hd::openSettings)
        }
        "device" -> {
            SyncRows()
            HubRows()
            Choice("Run setup again", "AniList, where your videos come from, subtitles and downloads", "Run") { Setup.open = true }
            Choice("Keep syncing when kumapie is closed", "Closing keeps kumapie in the tray (Open / Quit) and it starts with Windows", if (Background.on) "On" else "Off", Background::flip)
        }
        "storage" -> {
            SavedFolderRow()
            DeleteWatchedRow(settings)
            Choice("Log for bug reports", "Click to open its folder, then send log.txt", logFile.path) {
                runCatching { java.awt.Desktop.getDesktop().open(logFile.parentFile.apply { mkdirs() }) }
            }
        }
    }
}

@Composable
internal fun DeleteWatchedRow(settings: Settings) {
    var deleteWatched by remember { mutableStateOf(settings.prefs.getBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, true)) }
    Choice("Delete watched episodes a day after", "Saved episodes you finished", if (deleteWatched) "On" else "Off") {
        deleteWatched = !deleteWatched; settings.prefs.edit().putBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, deleteWatched).apply()
    }
}

@Composable
private fun HubRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var asked by remember { mutableStateOf(PcHub.asked()) }
    var paired by remember { mutableStateOf(PcHub.paired()) }
    var forgetting by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(PcHub.on) {
        open = withContext(Dispatchers.IO) { Firewall.allowed() }
        while (PcHub.on) { asked = PcHub.asked(); paired = PcHub.paired(); kotlinx.coroutines.delay(2_000) }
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
        if (paired.isNotEmpty()) Line("Paired devices", Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, top = 6.dp))
        paired.forEach { d ->
            Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Line(if (forgetting == d) "Forget $d? It stops syncing until you pair it again." else d, Look.body.copy(fontSize = 15.sp), Modifier.weight(1f))
                if (forgetting == d) {
                    Button("Yes, forget", primary = true) { PcHub.forget(d); forgetting = null; paired = PcHub.paired() }
                    Button("Cancel") { forgetting = null }
                } else Button("Forget") { forgetting = d }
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
            Look.body.copy(color = Look.muted, fontSize = 12.sp), maxLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(address, { address = it }, Modifier.widthIn(min = 260.dp, max = 360.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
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
internal fun Choice(label: String, hint: String, value: String, onClick: (() -> Unit)?) =
    Row(Modifier.fillMaxWidth().background(block(6)).then(if (onClick != null) Modifier.clicks(onClick) else Modifier).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Line(label, Look.body.copy(fontSize = 16.sp))
            Line(hint, Look.body.copy(color = Look.muted, fontSize = 12.sp))
        }
        Line(value, Look.mono.copy(color = if (onClick != null) Look.accent else Look.muted, fontSize = 13.sp), Modifier.padding(start = 16.dp).widthIn(max = 380.dp))
    }

@Composable
private fun Field(label: String, initial: String, mask: Boolean = false, filter: (String) -> String = { it }, width: androidx.compose.ui.unit.Dp = 320.dp, save: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(label, Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
        BasicTextField(text, { text = filter(it); save(text) }, Modifier.width(width).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp),
            textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
            visualTransformation = if (mask) PasswordVisualTransformation() else VisualTransformation.None)
    }
}
