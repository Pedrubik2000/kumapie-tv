package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import io.github.pedrubik2000.kumapie.ui.AccentPresets
import io.github.pedrubik2000.kumapie.ui.Colors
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
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.lang.CardFrequency
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import io.github.pedrubik2000.kumapie.ui.block

internal val SECTIONS get() = listOf(
    "watching" to tr("Watching"), "lookup" to tr("Looking up words"), "review" to tr("Review"), "shows" to tr("Shows"),
    "sources" to tr("Video sources"), "sync" to tr("Sync"), "device" to tr("On this device"),
)

@Composable
fun SettingsScreen(start: String = SECTIONS.first().first, startPage: String? = null) {
    val settings = remember { Settings(android.content.Context()) }
    var open by remember { mutableStateOf(start) }
    var page by remember { mutableStateOf(startPage) }
    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.width(240.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
            Caps(tr("Settings"), Modifier.padding(bottom = 18.dp), color = Look.accent, size = 15.sp)
            SECTIONS.forEach { (key, title) ->
                Line(title, Look.body.copy(color = if (key == open) Look.ink else Look.muted, fontSize = 16.sp, fontWeight = if (key == open) FontWeight.SemiBold else FontWeight.Normal),
                    Modifier.fillMaxWidth().drawBehind { if (key == open) drawRect(Look.accent, size = size.copy(width = 3.dp.toPx())) }
                        .clicks { open = key; page = null }.padding(horizontal = 16.dp, vertical = 9.dp))
            }
        }
        androidx.compose.runtime.key(open, page) {
            Column(Modifier.weight(1f, fill = false).widthIn(max = 760.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when (page) {
                    "dicts" -> DictionariesPage { page = null }
                    "addons" -> AddonsPage(settings) { page = null }
                    else -> {
                        Line(SECTIONS.first { it.first == open }.second, Look.body.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold), Modifier.padding(bottom = 6.dp))
                        SectionContent(settings, open) { page = it }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Part(title: String) = Caps(title, Modifier.padding(top = 18.dp, bottom = 5.dp), color = Look.accent)

@Composable
private fun SectionContent(settings: Settings, key: String, openPage: (String) -> Unit) {
    when (key) {
        "watching" -> {
            Part(tr("Subtitles"))
            var subtitles by remember { mutableStateOf(settings.subtitles) }
            Choice(tr("Subtitles"), tr("Click to cycle"), subtitles.label(Lang.JAPANESE)) { subtitles = subtitles.next(); settings.subtitles = subtitles }
            var songs by remember { mutableStateOf(settings.songLyrics) }
            Choice(tr("Song lyrics"), tr("Openings and endings, from the subtitles"), if (songs) tr("On") else tr("Off")) {
                songs = !songs
                settings.songLyrics = songs
            }
            Part(tr("Subtitle style"))
            SubtitleStyleRows(settings)
            Part(tr("Player"))
            var step by remember { mutableStateOf(settings.seekStep) }
            Choice(tr("← → on the keyboard"), tr("The line before / after if it's this close, else this far"), tr("%d s", step)) {
                step = STEP_SECONDS[(STEP_SECONDS.indexOf(step) + 1) % STEP_SECONDS.size]
                settings.seekStep = step
            }
            var skip by remember { mutableStateOf(settings.skipSongs) }
            Choice(tr("Skip songs"), tr("Openings and endings"), skip.replaceFirstChar(Char::uppercase)) {
                skip = when (skip) { SKIP_OFF -> SKIP_OPENING; SKIP_OPENING -> SKIP_BOTH; else -> SKIP_OFF }; settings.skipSongs = skip
            }
            Line(tr("Pausing, speed and the audio track stay in the player's options."), Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, top = 4.dp))
            Part(tr("Word colouring"))
            WordColouringRows(settings)
        }
        "lookup" -> {
            Part(tr("Dictionaries"))
            DictProfilesRow()
            DictionariesLinkRow { openPage("dicts") }
            LookupSettings(settings)
            Part("Hachidori")
            Choice(tr("Hachidori settings"), Hd.problem ?: if (Hd.ready) tr("Popup look, scanning, audio and Anki, in their own window") else tr("Starting…"),
                tr("Open"), Hd::openSettings.takeIf { Hd.ready })
        }
        "review" -> {
            Part(tr("Cards"))
            CardsToRows()
            if (!CardsTo.anki) {
                ReviewRows(settings)
                val cards by androidx.compose.runtime.produceState<Int?>(null) { value = withContext(Dispatchers.IO) { runCatching { Store.own.counts().cards }.getOrNull() } }
                Choice(tr("Cards"), tr("In your reviews"), cards?.toString() ?: "…", null)
            }
            Part(tr("Known words"))
            KnownWordsRows(settings)
        }
        "shows" -> {
            Part("AniList")
            AniListRows(settings)
            Part(tr("Home"))
            Choice(tr("No spoilers"), tr("Blur pictures of episodes you haven't watched"), if (NoSpoilers.on) tr("On") else tr("Off"), NoSpoilers::flip)
            Part(tr("Titles"))
            MatchRows(settings)
            var characters by remember { mutableStateOf(settings.seriesCharacters) }
            Choice(tr("Characters of each series"), tr("Faces and names, made when it first opens"), if (characters) tr("On") else tr("Off")) {
                characters = !characters; settings.seriesCharacters = characters; PcCharacters.prune(settings)
            }
            Field("TMDB key", settings.tmdbKey, mask = true) { settings.tmdbKey = it }
            Line(io.github.pedrubik2000.kumapie.lang.TitleDifficulty.credit(), Look.mono, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        "sources" -> {
            Part(tr("Accounts and addons"))
            RdRows(settings)
            var torrents by remember { mutableStateOf(settings.torrents) }
            Choice(tr("Torrents"), tr("Stream torrents without Real-Debrid"), if (torrents) tr("On") else tr("Off")) { torrents = !torrents; settings.streamTorrents(torrents) }
            Choice(tr("Stremio addons"), tr("Titles (Kitsu), links (a torrent addon with your debrid key) or subtitles (OpenSubtitles v3)."), tr("Open")) { openPage("addons") }
            Part(tr("Subtitle sources"))
            OpenSubtitlesRow(settings)
            JimakuRows(settings)
            Part(tr("Files"))
            FolderRow(settings)
            SavedFolderRow()
            DeleteWatchedRow(settings)
        }
        "sync" -> {
            SyncRows()
            HubRows()
            Choice(tr("Keep syncing when kumapie is closed"), tr("Closing keeps kumapie in the tray (Open / Quit) and it starts with Windows"), if (Background.on) tr("On") else tr("Off"), Background::flip)
        }
        "device" -> {
            Part(tr("Language and look"))
            val menus = listOf("" to tr("Windows' language"), "en" to "English", "es" to "Español")
            var menu by remember { mutableStateOf(settings.menuLanguage) }
            Choice(tr("Menu language"), tr("Language of the menus"), (menus.firstOrNull { it.first == menu } ?: menus[0]).second) {
                menu = menus[(menus.indexOfFirst { it.first == menu } + 1) % menus.size].first
                settings.menuLanguage = menu
            }
            AccentRow(settings)
            Part(tr("Storage"))
            Choice(tr("Store"), tr("Where your cards are kept"), Store.dbFile.path, null)
            FirewallRows()
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 18.dp))
            Choice(tr("Run setup again"), tr("AniList, where your videos come from, subtitles and downloads"), tr("Run")) { Setup.open = true }
            Choice(tr("Log for bug reports"), tr("Click to open its folder, then send log.txt"), logFile.path) {
                runCatching { java.awt.Desktop.getDesktop().open(logFile.parentFile.apply { mkdirs() }) }
            }
            Line(tr("version %s", System.getProperty("jpackage.app-version") ?: "dev"), Look.mono, Modifier.padding(start = 20.dp, top = 8.dp))
        }
    }
}

@Composable
private fun AccentRow(settings: Settings) {
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Line(tr("Accent colour"), Look.body.copy(fontSize = 16.sp))
            Line(tr("Focus, tabs, progress"), Look.body.copy(color = Look.muted, fontSize = 12.sp))
        }
        Line(tr(AccentPresets.first { it.color == Look.accent }.name), Look.mono.copy(color = Look.accent))
        AccentPresets.forEach { preset ->
            Box(Modifier.size(32.dp).background(preset.color).clicks {
                settings.accent = preset.key
                Colors.accent = preset.color
            }, contentAlignment = Alignment.Center) {
                if (Look.accent == preset.color) Line("✓", Look.body.copy(color = androidx.compose.ui.graphics.Color.Black))
            }
        }
    }
}

@Composable
internal fun DeleteWatchedRow(settings: Settings) {
    var deleteWatched by remember { mutableStateOf(settings.prefs.getBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, true)) }
    Choice(tr("Delete watched episodes a day after"), tr("Saved episodes you finished"), if (deleteWatched) tr("On") else tr("Off")) {
        deleteWatched = !deleteWatched; settings.prefs.edit().putBoolean(io.github.pedrubik2000.kumapie.lang.DeleteWatched.KEY, deleteWatched).apply()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewRows(settings: Settings) {
    val prefs = settings.prefs
    val limits = remember { SettingsSync.limits(prefs) }
    val digits = { v: String -> v.filter(Char::isDigit).take(4) }
    Field(tr("New cards a day"), limits.newPerDay.toString(), filter = digits, width = 96.dp) { it.toIntOrNull()?.let { n -> prefs.edit().putInt(SettingsSync.NEW_PER_DAY, n).apply() } }
    Field(tr("Reviews a day"), limits.maxPerDay.toString(), filter = digits, width = 96.dp) { it.toIntOrNull()?.let { n -> prefs.edit().putInt(SettingsSync.MAX_PER_DAY, n).apply() } }
    Line(tr("Counted across all your devices."), Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, bottom = 6.dp))
    val dicts by PcDicts.yomitan.all.collectAsState()
    var order by remember { mutableStateOf(CardFrequency.order(prefs)) }
    val choices = listOf(CardFrequency.FOLLOW to tr("Follow Hachidori"), "harmonic" to tr("Harmonic mean"), "average" to tr("Average rank")) +
        dicts.filter { it.enabled && it.freq > 0 }.map { "dict:${it.title}" to it.title } + listOf(CardFrequency.MINED to tr("Oldest mined first"))
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Line(tr("New cards order"), Look.body.copy(fontSize = 16.sp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (value, label) -> Chip(label, order == value) { order = value; prefs.edit().putString(SettingsSync.NEW_ORDER, value).apply() } }
        }
        Line(tr("Words without a frequency come last."), Look.body.copy(color = Look.muted, fontSize = 12.sp))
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
internal fun Field(label: String, initial: String, mask: Boolean = false, filter: (String) -> String = { it }, width: androidx.compose.ui.unit.Dp = 320.dp, save: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(label, Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
        BasicTextField(text, { text = filter(it); save(text) }, Modifier.width(width).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp),
            textStyle = Look.body.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
            visualTransformation = if (mask) PasswordVisualTransformation() else VisualTransformation.None)
    }
}
