package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import io.github.pedrubik2000.kumapie.update.Updater

@Composable
internal fun SubtitlesGroup(settings: Settings, first: FocusRequester) {
    var font by remember { mutableStateOf(settings.japaneseFont) }
    StepperRow(tr("Japanese subtitle font"), tr("Shown in the line below"), JapaneseFonts.label(font), Modifier.focusRequester(first)) { by ->
        font = JapaneseFonts.NAMES[(JapaneseFonts.NAMES.indexOf(font) + by).mod(JapaneseFonts.NAMES.size)]
        settings.japaneseFont = font
    }
    Text(JapaneseFonts.SAMPLE, fontSize = 26.sp, color = Colors.text, fontFamily = JapaneseFonts.family(font), maxLines = 1, softWrap = false,
        modifier = Modifier.padding(horizontal = 16.dp))
    if (settings.server.isEmpty()) JimakuRows(settings)
}

@Composable
internal fun WordsGroup(settings: Settings, first: FocusRequester, colour: FocusRequester, onColouring: () -> Unit) {
    SetRow(tr("Word colouring"), tr("Opens its own screen."), Modifier.focusRequester(first).focusRequester(colour), RowHint.OPEN, onOk = onColouring) {
        SetValue((if (settings.plainWords) tr("off (lookup only)") else tr("on")) + "  ›", it)
    }
    SetDictionaries(settings)
}

@Composable
internal fun ShowsGroup(settings: Settings, first: FocusRequester) {
    TvAniList(settings, Modifier.focusRequester(first))
    var blur by remember { mutableStateOf(settings.blurUnwatched) }
    ToggleRow(tr("Blur episodes I haven't watched"), tr("No spoilers"), blur) { blur = !blur; settings.blurUnwatched = blur }
    TvNotForMe(settings)
}

@Composable
internal fun SetDictionaries(settings: Settings) {
    val context = LocalContext.current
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
    val mb = io.github.pedrubik2000.kumapie.lang.Recommended::mb
    SetHeading(tr("Japanese dictionaries"))
    if (japanese.isEmpty()) SetPlain(tr("None yet."), "")
    japanese.forEach { d -> SetPlain(d.title, sizes[d.folder]?.let { "${mb(it)} MB" } ?: "") }
    SetStatus(tr("Free on this TV: %d MB", mb(free)))
    ActionRow(tr("Add a dictionary"), tr("From your phone, with a QR code"), if (phone) tr("Hide the QR code") else tr("Show QR code")) { phone = !phone }
    val shown = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (phone) Column(Modifier.padding(start = 16.dp).bringIntoViewRequester(shown)) { PhonePage(settings, SetupPart.KEYS) }
    androidx.compose.runtime.LaunchedEffect(phone) { if (phone) { kotlinx.coroutines.delay(100); shown.bringIntoView() } }
}

@Composable
internal fun RemoteGroup(settings: Settings, first: FocusRequester, buttons: FocusRequester, help: MutableState<Boolean>, onButtons: () -> Unit) {
    SetRow(tr("Change buttons"), tr("Choose what each button does"), Modifier.focusRequester(first).focusRequester(buttons), RowHint.OPEN, onOk = onButtons) {
        SetPill(tr("Open"), it)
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
