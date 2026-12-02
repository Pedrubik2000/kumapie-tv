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

/** Mono dim line over a page title ("Step 1 of 5 · Optional"). */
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

/** Square 16 % box; light fill with a black tick when on. */
@Composable
internal fun OnbCheck(checked: Boolean, description: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = description }
        .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange), contentAlignment = Alignment.Center) {
        Box(Modifier.size(20.dp).background(if (checked) Colors.text.copy(alpha = if (enabled) 1f else 0.6f) else block(16)), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
        }
    }

@Composable
private fun OnbCheckRow(checked: Boolean, text: String, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OnbCheck(checked, text, onChange = onChange)
        Text(text, color = Colors.text, fontSize = 14.sp, modifier = Modifier.padding(start = 2.dp))
    }

/** Radio block: 6 % block, the chosen one carries an accent bar on its left edge and a light dot. */
@Composable
internal fun OnbRadioCard(selected: Boolean, title: String, subtitle: String, onSelect: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(block(6)).selectable(selected, role = Role.RadioButton, onClick = onSelect).sizeIn(minHeight = 56.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(56.dp).background(if (selected) Colors.accent else Color.Transparent))
        Box(Modifier.padding(start = 12.dp).size(18.dp).background(if (selected) Colors.text else block(16), androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(7.dp).background(Color.Black, androidx.compose.foundation.shape.CircleShape))
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, color = Colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Glass.dim, fontSize = 11.sp, fontFamily = LookFonts.mono)
        }
    }

@Composable
internal fun onbFieldColors() = TextFieldDefaults.colors(focusedContainerColor = block(14), unfocusedContainerColor = block(8), errorContainerColor = block(8),
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
    cursorColor = Colors.accent, focusedLabelColor = Colors.accent, unfocusedLabelColor = Colors.dim, errorLabelColor = Colors.unknown)

@Composable
internal fun OnbFieldLabel(text: String) = Text(text.uppercase(), fontFamily = LookFonts.mono, fontSize = 11.sp, letterSpacing = 1.5.sp)

@Composable
private fun CopiedCard(title: String, line: String) =
    Column(Modifier.fillMaxWidth().background(block(6)).padding(16.dp)) {
        Text(title, color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(line, color = Glass.dim, fontSize = 13.sp)
    }

/** Same checks as the shared KeyField (kept for the other screens), drawn as a block with a mono value. */
@Composable
private fun OnbKeyField(value: String, onChange: (String) -> Unit, label: String, service: KeyService) {
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf<String?>(null) }
    fun check() {
        if (value.isBlank() || value == checked) return
        checked = value; result = "checking"
        scope.launch { result = checkKey(service, value) }
    }
    TextField(value, { v -> onChange(v.trim()); if (v.trim() != checked) result = null }, Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) check() },
        singleLine = true, shape = RectangleShape, isError = result == "rejected",
        textStyle = TextStyle(fontFamily = LookFonts.mono, fontSize = 14.sp),
        label = { OnbFieldLabel(label) },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconButton(onClick = { shown = !shown }) { Icon(if (shown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (shown) tr("Hide") else tr("Show"), tint = Colors.dim) } },
        colors = onbFieldColors())
    result?.let { r ->
        Text(when {
            r == "checking" -> tr("Checking with %s…", service.label)
            r == "ok" -> tr("✓ %s accepted it.", service.label)
            r == "rejected" -> tr("%1\$s didn't accept this key. Copy it again from %2\$s.", service.label, service.where)
            r == "offline" -> tr("Couldn't reach %s to check it. It's saved and will be tried when you make an episode.", service.label)
            else -> tr("%1\$s answered %2\$s. It's saved; try again later.", service.label, r.removePrefix("http "))
        }, color = if (r == "rejected") Colors.unknown else Colors.dim, fontSize = 13.sp)
    }
}

/** Menu language, "I speak" and (with a server) who the device belongs to as chips: same settings as the shared MenuLanguage. */
@Composable
private fun LanguageChoices(settings: Settings) {
    val context = LocalContext.current
    CapsLabel(tr("Menu language"), color = Colors.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf("" to tr("Phone's language"), "en" to "English", "es" to "Español").forEach { (code, label) ->
            GlassChip(label, settings.menuLanguage == code) { settings.menuLanguage = code; (context as? android.app.Activity)?.recreate() }
        }
    }
    CapsLabel(tr("I speak"), color = Colors.dim, modifier = Modifier.padding(top = 12.dp))
    Text(tr("Meanings and the second subtitle line come in this language."), color = Glass.dim, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf("en" to "English", "es" to "Español").forEach { (code, label) ->
            GlassChip(label, settings.speaks == code) { settings.speaks = code; (context as? android.app.Activity)?.recreate() }
        }
    }
    if (settings.server.isEmpty()) return
    CapsLabel(tr("This device belongs to"), color = Colors.dim, modifier = Modifier.padding(top = 12.dp))
    Text(tr("Episodes made here go to the PC, and the PC's new episodes come here (on Wi-Fi)."), color = Glass.dim, fontSize = 13.sp)
    var owner by remember { mutableStateOf(settings.owner) }
    var asking by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun setOwner(key: String) {
        owner = key
        settings.owner = key
        if (key.isNotBlank()) {
            io.github.pedrubik2000.kumapie.mobile.local.SyncWorker.schedule(context)
            io.github.pedrubik2000.kumapie.mobile.local.SyncWorker.now(context)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf("pedro" to "Pedro", "" to tr("Nobody (no sync)")).forEach { (key, label) ->
            GlassChip(label, owner == key) { if (owner.isBlank() || key == owner) setOwner(key) else asking = key to label }
        }
    }
    asking?.let { (key, name) ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { asking = null },
            title = { Text(if (key.isBlank()) tr("Stop syncing this device?") else tr("Make this %s's device?", name)) },
            text = { Text(if (key.isBlank()) tr("Episodes made here stay on this device, and the PC's new episodes stop coming here.")
                else tr("Episodes made here will go to %1\$s's library on the PC, and this device's known words will count as %1\$s's.", name)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { setOwner(key); asking = null }) {
                Text(if (key.isBlank()) tr("Stop syncing") else tr("Yes, it's %s's", name)) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { asking = null }) { Text(tr("Cancel")) } })
    }
}

@Composable
internal fun LanguagePage(settings: Settings, onContinue: () -> Unit) {
    PageHead("", tr("Language"), "")
    LanguageChoices(settings)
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
        TextField(anilist, { anilist = it; said = null }, Modifier.fillMaxWidth(), label = { OnbFieldLabel(tr("AniList username")) }, singleLine = true,
            shape = RectangleShape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), colors = onbFieldColors())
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
        OnbKeyField(rd, { rd = it; settings.rdToken = it }, tr("Real-Debrid token"), KeyService.REAL_DEBRID)
        var torrents by remember { mutableStateOf(settings.torrents) }
        Row(Modifier.fillMaxWidth().background(block(6)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(tr("Stream torrents without Real-Debrid"), color = Colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Downloads the video on this device and shares pieces with others while it plays. Your IP address is visible to them: a VPN is wise."), fontSize = 12.sp, color = Colors.dim)
            }
            LookSwitch(torrents) { torrents = !torrents; settings.streamTorrents(torrents) }
        }
        TextCaps(tr("Open jimaku.cc"), { open("https://jimaku.cc/login") })
        OnbKeyField(jimaku, { jimaku = it; settings.jimakuKey = it }, tr("Jimaku API key"), KeyService.JIMAKU)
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
    Text(tr("Word splitter: %s", modelState ?: if (model.isReady) tr("✓ ready") else tr("Starting…")), color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(14.dp))
    StepBar { Pill(tr("Start watching"), onFinish, primary = true) }
}
