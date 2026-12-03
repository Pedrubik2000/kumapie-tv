package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.launch

internal object SettingsFocus { var returning = false; var group = 0; var reopen = false }

internal class SettingsActions(val onSaved: () -> Unit, val onUpdate: (Updater.Release) -> Unit, val onColouring: () -> Unit, val onButtons: () -> Unit, val onStyle: () -> Unit)

internal enum class SettingsCat {
    SUBTITLES, WORDS, SHOWS, SOURCES, REMOTE, LANGUAGE, SYNC, THIS_TV;

    fun title(): String = when (this) {
        SUBTITLES -> tr("Subtitles")
        WORDS -> tr("Words")
        SHOWS -> tr("Shows")
        SOURCES -> tr("Video sources")
        REMOTE -> tr("Remote")
        LANGUAGE -> tr("Language and colour")
        SYNC -> tr("Sync")
        THIS_TV -> tr("This TV")
    }
}

internal fun settingsCats(settings: Settings): List<SettingsCat> = SettingsCat.entries.filter { it != SettingsCat.SOURCES || settings.server.isEmpty() }

@Composable
internal fun SettingsScreen(settings: Settings, api: io.github.pedrubik2000.kumapie.data.Discovery, nav: RailNav, onSaved: () -> Unit, onUpdate: (Updater.Release) -> Unit,
                   onButtons: () -> Unit = {}) {
    val back = remember { SettingsFocus.returning.also { SettingsFocus.returning = false } }
    val cats = settingsCats(settings)
    var catAt by remember { mutableIntStateOf(if (back) SettingsFocus.group else 0) }
    val group = cats.indexOfFirst { it.ordinal == catAt }.coerceAtLeast(0)
    SettingsFocus.group = cats[group].ordinal
    val groups = remember { List(SettingsCat.entries.size) { FocusRequester() } }
    val first = remember { FocusRequester() }
    val buttons = remember { FocusRequester() }
    val colour = remember { FocusRequester() }
    val help = remember { mutableStateOf(settings.showHelp) }
    val hint = remember { mutableStateOf(RowHint.GROUPS) }
    val scroll = remember(group) { ScrollState(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var colouring by remember { mutableStateOf(false) }
    var fromColouring by remember { mutableStateOf(false) }
    var styling by remember { mutableStateOf(false) }
    if (styling) return SubtitleStylePage(settings, english = true, onBack = { styling = false; fromColouring = true }, sample = true)
    if (colouring) return TvWordColouring(settings, onboarding = false, onBack = {
        colouring = false
        fromColouring = true
    })
    val actions = SettingsActions(onSaved, onUpdate, { colouring = true }, { SettingsFocus.returning = true; SettingsFocus.group = cats[group].ordinal; onButtons() }, { styling = true })
    TvPage(api, RailAt.SETTINGS, nav, toContent = groups[group]) {
        CompositionLocalProvider(LocalToGroups provides { runCatching { groups[group].requestFocus() } },
            LocalRowHint provides { hint.value = it }) {
            Row(Modifier.fillMaxSize().padding(end = 32.dp, top = 8.dp)) {
                GroupColumn(cats, group, groups, first, hint.value, help.value) { catAt = cats[it].ordinal; hint.value = RowHint.GROUPS; scope.launch { scroll.scrollTo(0) } }
                Spacer(Modifier.width(32.dp))
                SettingsPage(cats[group], settings, FocusTargets(first, buttons, colour, groups[group]), scroll, help, actions)
            }
        }
    }
    LaunchedEffect(Unit) {
        if (fromColouring) {
            fromColouring = false
            runCatching { colour.requestFocus() }
        } else if (back) runCatching { (if (cats[group] == SettingsCat.REMOTE) buttons else first).requestFocus() }
        else runCatching { groups[group].requestFocus() }
    }
}

@Composable
private fun GroupColumn(cats: List<SettingsCat>, group: Int, groups: List<FocusRequester>, first: FocusRequester, hint: RowHint, help: Boolean, onGroup: (Int) -> Unit) {
    Column(Modifier.width(250.dp).fillMaxHeight()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEachIndexed { i, cat -> GroupItem(cat.title(), i == group, groups[i], first, { onGroup(i) }) }
        }
        Spacer(Modifier.weight(1f))
        if (help) SettingsHints(hint)
    }
}

@Composable
private fun GroupItem(name: String, current: Boolean, me: FocusRequester, first: FocusRequester, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).height(IntrinsicSize.Min).focusRequester(me)
        .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
        .onKeyEvent {
            val enter = it.key == Key.DirectionRight || it.key == Key.DirectionCenter || it.key == Key.Enter
            if (enter && it.type == KeyEventType.KeyUp) runCatching { first.requestFocus() }
            enter
        }
        .semantics(mergeDescendants = true) {}
        .focusable()
        .background(if (focused) Arcade.accent else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(if (current && !focused) Arcade.accent else Color.Transparent))
        Text(name, color = if (focused) Color.Black else if (current) Colors.text else Colors.dim, fontSize = 16.sp, fontFamily = LookFonts.ui,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, modifier = Modifier.padding(start = 15.dp, top = 8.dp, bottom = 8.dp))
    }
}

@Composable
private fun SettingsHints(kind: RowHint) {
    val keys = when (kind) {
        RowHint.GROUPS -> listOf("▲▼" to tr("Group"), "▶" to tr("Open"))
        RowHint.STEP -> listOf("▲▼" to tr("Choose"), "◀▶" to tr("Change"), "BACK" to tr("Groups"))
        RowHint.TYPE -> listOf("▲▼" to tr("Choose"), "OK" to tr("Type"), "BACK" to tr("Groups"))
        RowHint.OPEN -> listOf("▲▼" to tr("Choose"), "OK" to tr("Open"), "BACK" to tr("Groups"))
        RowHint.DO -> listOf("▲▼" to tr("Choose"), "OK" to tr("Do it"), "BACK" to tr("Groups"))
    }
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { (k, word) ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                KeyCap(k)
                Text(word, color = Colors.dim, fontSize = 14.sp)
            }
        }
    }
}

internal class FocusTargets(val first: FocusRequester, val buttons: FocusRequester, val colour: FocusRequester, val column: FocusRequester)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun SettingsPage(cat: SettingsCat, settings: Settings, t: FocusTargets, scroll: ScrollState, help: MutableState<Boolean>, actions: SettingsActions) {
    val toGroups = LocalToGroups.current
    val fade = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    Box(Modifier.fillMaxSize().drawWithContent {
        drawContent()
        if (scroll.value > 0) drawRect(Brush.verticalGradient(listOf(Arcade.background, Color.Transparent), 0f, fade), size = Size(size.width, fade))
        if (scroll.canScrollForward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Arcade.background), size.height - fade, size.height),
            Offset(0f, size.height - fade), Size(size.width, fade))
    }) {
        Column(Modifier.fillMaxSize().onBackKey { toGroups() }
            .focusProperties { exit = { when (it) { FocusDirection.Left -> t.column; FocusDirection.Up, FocusDirection.Down, FocusDirection.Right -> FocusRequester.Cancel; else -> FocusRequester.Default } } }
            .focusGroup().verticalScroll(scroll).padding(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(cat.title(), color = Colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = LookFonts.ui, modifier = Modifier.padding(bottom = 4.dp))
            when (cat) {
                SettingsCat.SUBTITLES -> SubtitlesGroup(settings, t.first, t.colour, actions.onStyle)
                SettingsCat.WORDS -> WordsGroup(settings, t.first, t.colour, actions.onColouring)
                SettingsCat.SHOWS -> ShowsGroup(settings, t.first)
                SettingsCat.SOURCES -> SourcesGroup(settings, t.first)
                SettingsCat.REMOTE -> RemoteGroup(settings, t.first, t.buttons, help, actions.onButtons)
                SettingsCat.LANGUAGE -> LanguageGroup(settings, t.first)
                SettingsCat.SYNC -> SyncGroup(settings, t.first, actions.onSaved)
                SettingsCat.THIS_TV -> ThisTvGroup(settings, t.first, actions.onUpdate)
            }
        }
    }
}

@Composable
internal fun UpdateRow(modifier: Modifier, onUpdate: (Updater.Release) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    ActionRow(tr("Updates"), status.ifEmpty { tr("Version %s", io.github.pedrubik2000.kumapie.BuildConfig.VERSION_NAME) }, tr("Check for updates"), modifier) {
        status = tr("Checking…")
        scope.launch {
            runCatching { Updater.newer() }
                .onSuccess { r -> if (r == null) status = tr("Up to date") else { status = ""; onUpdate(r) } }
                .onFailure { status = tr("Couldn't check: %s", it.message) }
        }
    }
}

const val ISSUES = "https://github.com/Pedrubik2000/kumapie-tv/issues"

@Composable
internal fun SetupLine(l: io.github.pedrubik2000.kumapie.data.SetupCheck.Line, shaded: Boolean = false) {
    val (mark, colour) = when (l.verdict) {
        io.github.pedrubik2000.kumapie.data.SetupCheck.Verdict.OK -> "✓" to Colors.text
        io.github.pedrubik2000.kumapie.data.SetupCheck.Verdict.WARN -> "!" to Colors.levelOne
        io.github.pedrubik2000.kumapie.data.SetupCheck.Verdict.FAIL -> "✕" to Colors.unknown
    }
    Row(Modifier.fillMaxWidth().background(if (shaded) block(6) else Color.Transparent).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(mark, color = colour, modifier = Modifier.width(24.dp))
        Text(l.what, color = Colors.text, modifier = Modifier.width(220.dp))
        Text(l.say, color = if (l.verdict == io.github.pedrubik2000.kumapie.data.SetupCheck.Verdict.OK) Colors.dim else colour, maxLines = 2,
            modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
internal fun <T> Debounced(value: T, source: Any? = null, apply: (T) -> Unit) {
    val applied = remember { arrayOf<Any?>(value, source) }
    if (applied[1] != source) { applied[1] = source; applied[0] = value }
    val latest by androidx.compose.runtime.rememberUpdatedState(value)
    val act by androidx.compose.runtime.rememberUpdatedState(apply)
    LaunchedEffect(value) {
        kotlinx.coroutines.delay(1_500)
        if (value != applied[0]) { applied[0] = value; act(value) }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (latest != applied[0]) { applied[0] = latest; act(latest) } } }
}
