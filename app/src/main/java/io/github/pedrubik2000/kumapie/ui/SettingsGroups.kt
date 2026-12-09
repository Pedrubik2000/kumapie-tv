package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SKIP_MODES
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.player.skipLabel
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.launch

@Composable
internal fun SubtitlesGroup(settings: Settings, first: FocusRequester, style: FocusRequester, onStyle: () -> Unit) {
    var font by remember { mutableStateOf(settings.japaneseFont) }
    StepperRow(tr("Japanese subtitle font"), tr("Shown in the line below"), JapaneseFonts.label(font), Modifier.focusRequester(first)) { by ->
        font = JapaneseFonts.NAMES[(JapaneseFonts.NAMES.indexOf(font) + by).mod(JapaneseFonts.NAMES.size)]
        settings.japaneseFont = font
    }
    Text(JapaneseFonts.SAMPLE, fontSize = 26.sp, color = Colors.text, fontFamily = JapaneseFonts.family(font), maxLines = 1, softWrap = false,
        modifier = Modifier.padding(horizontal = 16.dp))
    SetRow(tr("Subtitle style"), tr("Size, edge, place, English line."), Modifier.focusRequester(style), RowHint.OPEN, onOk = onStyle) {
        SetValue(settings.subtitleStyle.summary(JapaneseFonts.label(settings.japaneseFont)) + "  ›", it)
    }
    var songs by remember { mutableStateOf(settings.songLyrics) }
    ToggleRow(tr("Song lyrics"), tr("Openings and endings, from the subtitles"), songs) { songs = !songs; settings.songLyrics = songs }
    var skip by remember { mutableStateOf(settings.skipSongs) }
    StepperRow(tr("Skip songs"), tr("Off, or which songs skip by themselves"), skipLabel(skip)) { by ->
        skip = SKIP_MODES[(SKIP_MODES.indexOf(skip) + by).mod(SKIP_MODES.size)]
        settings.skipSongs = skip
    }
    if (settings.server.isEmpty()) JimakuRows(settings)
}

@Composable
internal fun WordsGroup(settings: Settings, first: FocusRequester, colour: FocusRequester, onColouring: () -> Unit) {
    SetRow(tr("Word colouring"), tr("Opens its own screen."), Modifier.focusRequester(first).focusRequester(colour), RowHint.OPEN, onOk = onColouring) {
        SetValue((if (settings.plainWords) tr("off (lookup only)") else tr("on")) + "  ›", it)
    }
    SetDictionaries(settings)
    FrequencyStyleRow(settings)
}

@Composable
internal fun FrequencyStyleRow(settings: Settings) {
    var style by remember { mutableStateOf(settings.frequencyStyle) }
    StepperRow(tr("Word frequency"), tr("On the word card"), if (style == "lists") tr("By list") else tr("Bar")) {
        style = if (style == "lists") "bar" else "lists"
        settings.frequencyStyle = style
    }
}

@Composable
internal fun ShowsGroup(settings: Settings, first: FocusRequester) {
    TvAniList(settings, Modifier.focusRequester(first))
    var classic by remember { mutableStateOf(settings.homeClassic) }
    StepperRow(tr("Home style"), tr("How the Home screen looks"), if (classic) tr("Classic") else tr("Netflix")) { classic = !classic; settings.homeClassic = classic }
    var fade by remember { mutableStateOf(settings.homeFade) }
    ToggleRow(tr("Fade pictures on Home"), tr("Smoother, but heavier on a slow TV"), fade) { fade = !fade; settings.homeFade = fade }
    TmdbRows(settings)
    var blur by remember { mutableStateOf(settings.blurUnwatched) }
    ToggleRow(tr("Blur episodes I haven't watched"), tr("No spoilers"), blur) { blur = !blur; settings.blurUnwatched = blur }
    var series by remember { mutableStateOf(settings.seriesCharacters) }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    ToggleRow(tr("Characters of each series"), tr("Faces and names, made when it first opens"), series) {
        series = !series; settings.seriesCharacters = series; io.github.pedrubik2000.kumapie.lang.SeriesCharacters.pruneSoon(app)
    }
    TvNotForMe(settings)
}

internal object DictOrder {
    fun <T> sorted(items: List<T>, stored: List<String>, folder: (T) -> String, title: (T) -> String): List<T> =
        items.sortedWith(compareBy({ stored.indexOf(folder(it)).let { i -> if (i < 0) Int.MAX_VALUE else i } },
            { io.github.pedrubik2000.kumapie.lang.CardDefinition.rank(title(it)) ?: Int.MAX_VALUE }))
}

@Composable
internal fun SetDictionaries(settings: Settings) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val yomitan = remember { io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.get(context.applicationContext) }
    val all by yomitan.all.collectAsState()
    val japanese = all.filter { it.lang == Lang.JAPANESE.code }
    val sizes by androidx.compose.runtime.produceState(emptyMap<String, Long>(), japanese) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            japanese.associate { d -> d.folder to java.io.File(yomitan.base, d.folder).walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        }
    }
    val free = remember(all) { yomitan.base.usableSpace }
    var phone by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val rows = remember { mutableMapOf<String, FocusRequester>() }
    val add = remember { FocusRequester() }
    val mb = io.github.pedrubik2000.kumapie.lang.Recommended::mb
    SetHeading(tr("Japanese dictionaries"))
    SetNote(tr("The top one shows first everywhere: lookups, the word card and new cards. Same order as on the phone."))
    if (japanese.isEmpty()) SetPlain(tr("None yet."), "")
    japanese.forEach { d ->
        androidx.compose.runtime.key(d.folder) {
            SetRow(d.title, sizes[d.folder]?.let { "${mb(it)} MB" } ?: "", Modifier.focusRequester(rows.getOrPut(d.folder) { FocusRequester() }), RowHint.OPEN,
                onOk = { menu = d.folder }) { SetValue("\u203a", it) }
        }
    }
    SetStatus(tr("Free on this TV: %d MB", mb(free)))
    ActionRow(tr("Add a dictionary"), tr("From your phone, with a QR code"), if (phone) tr("Hide the QR code") else tr("Show QR code"), Modifier.focusRequester(add)) { phone = !phone }
    val shown = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (phone) Column(Modifier.padding(start = 16.dp).bringIntoViewRequester(shown)) { PhonePage(settings, SetupPart.KEYS) }
    androidx.compose.runtime.LaunchedEffect(phone) { if (phone) { kotlinx.coroutines.delay(100); shown.bringIntoView() } }
    val at = japanese.indexOfFirst { it.folder == menu }
    if (menu != null && at >= 0) DictMenu(japanese[at].title, at, japanese.size, onClose = { returnTo = menu; menu = null },
        onMove = { by -> yomitan.move(japanese[at].folder, by) },
        onRemove = {
            val folder = japanese[at].folder
            returnTo = (japanese.getOrNull(at + 1) ?: japanese.getOrNull(at - 1))?.folder ?: ""
            scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { yomitan.delete(folder) }.onFailure { android.util.Log.w("kumapie", "dictionary not removed: $it") } }
            menu = null
        })
    androidx.compose.runtime.LaunchedEffect(menu, returnTo) {
        val to = returnTo
        if (menu == null && to != null) { returnTo = null; runCatching { (if (to.isEmpty()) add else rows.getValue(to)).requestFocus() } }
    }
}

@Composable
private fun DictMenu(title: String, at: Int, count: Int, onClose: () -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("up") }
    val up = remember { FocusRequester() }
    val down = remember { FocusRequester() }
    val remove = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(at, ask) {
        val target = when {
            ask -> cancel
            last == "remove" || count == 1 -> remove
            last == "down" -> if (at < count - 1) down else up
            else -> if (at > 0) up else down
        }
        target.focusSoon()
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f)).onBackKey(onBack = onClose)) {
            DialogBand {
                Text(title, color = Colors.text, fontSize = 24.sp, fontFamily = lookFace(title), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                if (ask) {
                    Text(tr("Remove %s?", title), color = Colors.dim, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(onClick = onRemove) { Caps(tr("Yes, remove")) }
                        Button(onClick = { ask = false }, modifier = Modifier.focusRequester(cancel)) { Caps(tr("Cancel")) }
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (at > 0) Button(onClick = { last = "up"; onMove(-1) }, modifier = Modifier.focusRequester(up)) { Caps(tr("Move up")) }
                    if (at < count - 1) Button(onClick = { last = "down"; onMove(1) }, modifier = Modifier.focusRequester(down)) { Caps(tr("Move down")) }
                    Button(onClick = { last = "remove"; ask = true }, modifier = Modifier.focusRequester(remove)) { Caps(tr("Remove")) }
                }
            }
        }
    }
}

@Composable
internal fun RemoteGroup(settings: Settings, first: FocusRequester, buttons: FocusRequester, help: MutableState<Boolean>, onButtons: () -> Unit) {
    SetRow(tr("Change buttons"), tr("Choose what each button does"), Modifier.focusRequester(first).focusRequester(buttons), RowHint.OPEN, onOk = onButtons) {
        SetPill(tr("Open"), it)
    }
    var step by remember { mutableStateOf(settings.seekStep) }
    StepperRow(tr("← → on the remote"), tr("The line before / after if it's this close, else this far"), "$step s") { by ->
        step = STEP_SECONDS[(STEP_SECONDS.indexOf(step).coerceAtLeast(0) + by).mod(STEP_SECONDS.size)]
        settings.seekStep = step
    }
    ToggleRow(tr("Help screen and key hints"), tr("Shown on every screen"), help.value) { help.value = !help.value; settings.showHelp = help.value }
}

@Composable
internal fun LanguageGroup(settings: Settings, first: FocusRequester) {
    val activity = LocalContext.current as? android.app.Activity
    val menus = listOf("" to tr("The TV's language"), "en" to "English", "es" to "Español")
    var menu by remember { mutableStateOf(settings.menuLanguage) }
    StepperRow(tr("Menu language"), tr("Language of the menus"), (menus.firstOrNull { it.first == menu } ?: menus[0]).second, Modifier.focusRequester(first)) { by ->
        menu = menus[(menus.indexOfFirst { it.first == menu }.coerceAtLeast(0) + by).mod(menus.size)].first
    }
    Debounced(menu) { code ->
        if (code == settings.menuLanguage) return@Debounced
        settings.menuLanguage = code
        if (code.isNotEmpty()) settings.speaks = code
        SettingsFocus.returning = true; SettingsFocus.reopen = true
        activity?.recreate()
    }
    AccentRow(settings)
}

@Composable
internal fun ThisTvGroup(settings: Settings, first: FocusRequester, onUpdate: (Updater.Release) -> Unit) {
    CheckSetupRow(settings, Modifier.focusRequester(first))
    DataRows(settings)
    UpdateRow(Modifier, onUpdate)
    SetHeading(tr("Ideas and bugs"))
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        val code = remember { qr(ISSUES, 320) }
        Image(code.asImageBitmap(), null, Modifier.size(140.dp).background(androidx.compose.ui.graphics.Color.White).padding(6.dp))
        Column {
            Text(tr("Report a bug or share an idea: scan this with your phone, or open"), color = Colors.text)
            Text(ISSUES, color = Colors.accent)
        }
    }
    Text(io.github.pedrubik2000.kumapie.lang.TitleDifficulty.credit(), color = Colors.dim, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}
