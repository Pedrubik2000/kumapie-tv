package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.KeyService
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.data.checkKey
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch

@Composable
internal fun OnbCaption(text: String, modifier: Modifier = Modifier) {
    if (text.isNotEmpty()) Text(text, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, letterSpacing = 0.5.sp, modifier = modifier)
}

@Composable
internal fun PageHead(caption: String, title: String, text: String) {
    OnbCaption(caption)
    Text(title, color = Colors.text, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
    if (text.isNotEmpty()) Text(text, color = Glass.dim, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
private fun OnbCheckRow(checked: Boolean, text: String, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ColourCheck(checked, text, onChange = onChange)
        Text(text, color = Colors.text, fontSize = 14.sp, modifier = Modifier.padding(start = 2.dp))
    }

@Composable
private fun CopiedCard(title: String, line: String) =
    Column(Modifier.fillMaxWidth().background(block(6)).padding(16.dp)) {
        Text(title, color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(line, color = Glass.dim, fontSize = 13.sp)
    }

@Composable
internal fun LanguagePage(settings: Settings, onContinue: () -> Unit) {
    PageHead("", tr("Language"), "")
    MenuLanguage(settings)
    StepBar { Pill(tr("Continue"), onContinue, primary = true) }
}

@Composable
internal fun AniListPage(settings: Settings, caption: String, copiedFrom: String?, onContinue: () -> Unit) {
    val scope = rememberCoroutineScope()
    var anilist by remember { mutableStateOf(settings.anilist) }
    var said by remember { mutableStateOf<String?>(null) }
    PageHead(caption, tr("AniList"), tr("Home, Library and Discover come from your AniList anime list."))
    if (copiedFrom != null) CopiedCard(settings.anilist, tr("%s · copied from %s", tr("AniList"), copiedFrom))
    else {
        LookTextField(anilist, { anilist = it; said = null }, Modifier.fillMaxWidth(), label = tr("AniList username"), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
        said?.let { Text(it, color = Colors.text, fontSize = 13.sp) }
        if (anilist.isNotBlank()) Pill(tr("Check"), {
            said = tr("Checking with %s…", "AniList")
            scope.launch {
                said = runCatching { AniList.rows(anilist.trim(), settings.prefs) }
                    .fold({ r -> tr("✓ %d titles in your lists", r.sumOf { it.second.size }) }, { it.message ?: it.toString() })
            }
        })
        AniListLogin(settings)
    }
    StepBar {
        Pill(tr("Continue"), {
            if (copiedFrom == null && (anilist.isNotBlank() || settings.anilistToken.isEmpty())) settings.anilist = anilist
            onContinue()
        }, primary = true)
    }
}

@Composable
internal fun VideosPage(settings: Settings, caption: String, copiedFrom: String?, onContinue: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var jimaku by remember { mutableStateOf(settings.jimakuKey) }
    var rd by remember { mutableStateOf(settings.rdToken) }
    var kitsu by remember { mutableStateOf(true) }
    var english by remember { mutableStateOf(true) }
    var said by remember { mutableStateOf("") }
    var failed by remember { mutableIntStateOf(0) }
    val checking = tr("Checking with %s…", "Real-Debrid")
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    PageHead(caption, tr("Videos & subtitles"), tr("Real-Debrid (paid) or torrents on this device stream the files Torrentio finds; Jimaku brings the Japanese subtitles."))
    if (copiedFrom != null) CopiedCard(tr("Real-Debrid + Jimaku keys"), tr("%s · copied from %s", tr("Videos"), copiedFrom))
    else {
        TextCaps(tr("Open real-debrid.com"), { open("https://real-debrid.com/apitoken") })
        KeyField(rd, { rd = it; settings.rdToken = it }, tr("Real-Debrid token"), KeyService.REAL_DEBRID)
        var torrents by remember { mutableStateOf(settings.torrents) }
        Row(Modifier.fillMaxWidth().background(block(6)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(tr("Stream torrents without Real-Debrid"), color = Colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Downloads the video on this device and shares pieces with others while it plays. Your IP address is visible to them: a VPN is wise."), fontSize = 12.sp, color = Colors.dim)
            }
            LookSwitch(torrents) { torrents = !torrents; settings.streamTorrents(torrents) }
        }
        TextCaps(tr("Open jimaku.cc"), { open("https://jimaku.cc/login") })
        KeyField(jimaku, { jimaku = it; settings.jimakuKey = it }, tr("Jimaku API key"), KeyService.JIMAKU)
        if (said.isNotEmpty()) Text(said, color = if (said == checking) Glass.dim else Colors.unknown, fontSize = 13.sp)
        OnbCheckRow(kitsu, tr("Kitsu: anime titles, posters and episodes to pick from")) { kitsu = it }
        OnbCheckRow(english, tr("English under the lines: OpenSubtitles (free, no account)")) { english = it }
    }
    if (copiedFrom == null) Text(tr("Skip: nothing plays until both keys are in"), color = Glass.dim, fontSize = 12.sp)
    StepBar {
        if (copiedFrom == null) TextCaps(tr("Skip"), { settings.setSources(kitsu, english, rd); onContinue() })
        Pill(tr("Continue"), {
            if (copiedFrom != null) onContinue()
            else if (said != checking) scope.launch {
                settings.setSources(kitsu, english, rd)
                said = checking
                val g = Startup.rdCheck(settings, failed)
                if (g == io.github.pedrubik2000.kumapie.data.RdGate.UNREACHABLE) failed++
                said = Startup.rdSay(g)
                if (g.mayFinish) onContinue()
            }
        }, primary = true)
    }
}

@Composable
internal fun DownloadsPage(library: Library, caption: String, onFinish: () -> Unit) {
    val context = LocalContext.current
    PageHead(caption, tr("Downloads"), tr("Two downloads, once: the Japanese dictionaries (meanings, about 33 MB) and the word splitter (about 80 MB). You can start watching while they finish."))
    val dicts = remember { YomitanDictionaries.get(context.applicationContext) }
    val noEngine = remember { io.github.pedrubik2000.kumapie.lang.dictionaryEngineError() }
    var dictSaid by remember { mutableStateOf(noEngine?.let { tr("Dictionaries can't run on this device: %s", it) }
        ?: if (dicts.of(Lang.JAPANESE).isNotEmpty()) tr("✓ ready") else tr("Starting…")) }
    LaunchedEffect(Unit) {
        if (noEngine == null && dicts.of(Lang.JAPANESE).isEmpty()) {
            runCatching { dicts.installRecommended(Lang.JAPANESE) { dictSaid = it } }
                .onSuccess { dictSaid = if (dicts.of(Lang.JAPANESE).isNotEmpty()) tr("✓ ready") else it.joinToString("\n") }
                .onFailure { dictSaid = it.message ?: it.toString() }
        }
    }
    val model = remember { JapaneseModel(context.applicationContext) }
    LaunchedEffect(Unit) { if (!model.isReady) model.download() }
    val modelState by remember { model.state() }.collectAsState(initial = null)
    Text(tr("Dictionaries: %s", dictSaid), color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().background(block(6)).padding(14.dp))
    val taking by io.github.pedrubik2000.kumapie.lang.OnboardingDicts.state.collectAsState()
    taking?.let { Text(it.line, color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(14.dp)) }
    Text(tr("Word splitter: %s", modelState ?: if (model.isReady) tr("✓ ready") else tr("Starting…")), color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(14.dp))
    StepBar { Pill(tr("Start watching"), onFinish, primary = true) }
}
