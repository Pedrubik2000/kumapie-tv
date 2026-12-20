package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.RdGate
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.OnboardingDicts
import io.github.pedrubik2000.kumapie.lang.Pairing
import io.github.pedrubik2000.kumapie.lang.Recommended
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOW_SPACE_MB = 500L

@Composable
internal fun StepBody(settings: Settings, pairing: Pairing, nav: StepNav, step: String, onLang: (String) -> Unit) {
    when (step) {
        Onboarding.SYNC -> SyncStep(settings, pairing, nav, onLang)
        Onboarding.WATCHING -> WatchingStep(settings, nav)
        Onboarding.LOOKUP -> LookupStep(settings, nav)
        Onboarding.REVIEW -> ReviewStep(settings, nav)
        Onboarding.SHOWS -> ShowsStep(settings, nav)
        Onboarding.SOURCES -> SourcesStep(settings, nav)
        else -> DeviceStep(settings, nav, onLang)
    }
}

@Composable
internal fun StepFoot(label: String, focus: FocusRequester, onContinue: () -> Unit, onLater: (() -> Unit)? = null, autofocus: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TvContinue(label, Modifier.focusRequester(focus), onContinue)
        if (onLater != null) {
            Text(tr("or") + " ", color = Colors.dim, fontSize = 16.sp)
            TvLink(tr("Later"), onClick = onLater)
        }
    }
    if (autofocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun SyncStep(settings: Settings, pairing: Pairing, nav: StepNav, onLang: (String) -> Unit) {
    var asked by remember { mutableStateOf(Onboarding.SYNC in Onboarding.done(settings.prefs)) }
    if (asked) TvMainRole(settings, nav.caption(Onboarding.SYNC)) { nav.advance(Onboarding.SYNC) }
    else TvMainDevice(settings.prefs, pairing, nav.caption(Onboarding.SYNC)) { asked = true; onLang(settings.menuLanguage) }
}

@Composable
private fun WatchingStep(settings: Settings, nav: StepNav) {
    val switch = remember { FocusRequester() }
    val foot = remember { FocusRequester() }
    var colours by remember { mutableStateOf(!settings.plainWords) }
    TvStepHeader(nav.caption(Onboarding.WATCHING), Onboarding.label(Onboarding.WATCHING),
        tr("Colour words in the subtitles by what you know, so new words stand out while you watch."))
    TvColourCard(colours, switch) { colours = it; settings.plainWords = !it }
    StepFoot(tr("Continue") + " ›", foot, { nav.advance(Onboarding.WATCHING) }, { nav.advance(Onboarding.WATCHING) }, autofocus = false)
    LaunchedEffect(Unit) { runCatching { switch.requestFocus() } }
}

internal fun lookupReady(unsupported: Boolean, installed: Boolean, fetching: Boolean, copying: Boolean, splitterReady: Boolean, splitterWorking: Boolean) =
    unsupported || ((installed || fetching || copying) && (splitterReady || splitterWorking))

@Composable
private fun LookupStep(settings: Settings, nav: StepNav) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    TvStepHeader(nav.caption(Onboarding.LOOKUP), Onboarding.label(Onboarding.LOOKUP), tr("Dictionaries for lookups and the word splitter. They finish in the background."))
    LaunchedEffect(Unit) { startJapaneseDictionaries(context, settings) }
    val model = remember { JapaneseModel(context.applicationContext) }
    LaunchedEffect(Unit) { if (!model.isReady) model.download() }
    val modelState by remember { model.state() }.collectAsState(initial = null)
    var dicts by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf(false) }
    var free by remember { mutableLongStateOf(0L) }
    val yomitan = remember { YomitanDictionaries.get(context.applicationContext) }
    LaunchedEffect(Unit) {
        while (true) {
            dicts = dictionariesState(context, settings)
            installed = TvMining.yomitan.of(Lang.JAPANESE).isNotEmpty()
            free = yomitan.base.usableSpace
            delay(1000)
        }
    }
    val taking by OnboardingDicts.state.collectAsState()
    Text(tr("Dictionaries: %s", dicts), color = Colors.text, fontSize = 18.sp)
    taking?.let { Text(tvDictLine(it), color = Colors.text, fontSize = 18.sp) }
    Text(tr("Word splitter: %s", modelState ?: if (model.isReady) tr("✓ ready") else tr("Starting…")), color = Colors.text, fontSize = 18.sp)
    if (free > 0 && Recommended.mb(free) < LOW_SPACE_MB) Text(tr("Free on this TV: %d MB", Recommended.mb(free)), color = Colors.accent, fontSize = 18.sp)
    val ready = lookupReady(TvMining.unsupported != null, installed, TvMining.fetching != null, taking?.failed == false, model.isReady, modelState != null)
    if (ready) StepFoot(tr("Continue") + " ›", focus, { nav.advance(Onboarding.LOOKUP) })
    else Text(tr("Continue comes once the dictionaries and the word splitter are downloading. Wi-Fi only."), color = Colors.dim, fontSize = 16.sp)
}

@Composable
private fun ReviewStep(settings: Settings, nav: StepNav) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val language = remember { tvLanguages(context, settings).japanese }
    TvStepHeader(nav.caption(Onboarding.REVIEW), Onboarding.label(Onboarding.REVIEW), tr("Words you already know: they stay uncoloured and out of your reviews."))
    TvColourRight(settings, language)
    StepFoot(tr("Continue") + " ›", focus, { nav.advance(Onboarding.REVIEW) }, { nav.advance(Onboarding.REVIEW) })
}

@Composable
private fun ShowsStep(settings: Settings, nav: StepNav) {
    val focus = remember { FocusRequester() }
    var logged by remember { mutableStateOf(settings.anilistToken.isNotBlank()) }
    TvStepHeader(nav.caption(Onboarding.SHOWS), Onboarding.label(Onboarding.SHOWS), tr("Home, Library and Discover come from your AniList anime list."))
    if (logged) {
        Text("✓ " + if (settings.anilist.isBlank()) tr("Logged in to AniList") else tr("Logged in to AniList as %s", settings.anilist), color = Colors.text, fontSize = 20.sp)
        StepFoot(tr("Continue") + " ›", focus, { nav.advance(Onboarding.SHOWS) })
    } else {
        Text(tr("No AniList account? Make a free one at anilist.co, then log in here."), color = Colors.accent, fontSize = 18.sp)
        PhonePage(settings, SetupPart.ANILIST, onSaved = { logged = settings.anilistToken.isNotBlank() }, heading = false)
        val typed = remember { FocusRequester() }
        TypedAniList(settings, Modifier.focusRequester(typed)) { logged = settings.anilistToken.isNotBlank() }
        LaunchedEffect(Unit) { runCatching { typed.requestFocus() } }
        Text(tr("Waiting for your login…"), color = Colors.dim, fontSize = 16.sp)
    }
}

@Composable
private fun SourcesStep(settings: Settings, nav: StepNav) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var said by remember { mutableStateOf("") }
    var failed by remember { mutableIntStateOf(0) }
    val checking = tr("Checking with %s…", "Real-Debrid")
    TvStepHeader(nav.caption(Onboarding.SOURCES), Onboarding.label(Onboarding.SOURCES),
        tr("Real-Debrid (paid) or torrents on this device stream the files Torrentio finds; Jimaku brings the Japanese subtitles."))
    var met by remember { mutableStateOf(!Startup.rdMissing(settings) && settings.jimakuKey.isNotBlank()) }
    val saved = { said = ""; met = !Startup.rdMissing(settings) && settings.jimakuKey.isNotBlank() }
    PhonePage(settings, SetupPart.KEYS, onSaved = saved, heading = false)
    val typed = remember { FocusRequester() }
    TypedSources(settings, Modifier.focusRequester(typed), saved)
    if (!met) LaunchedEffect(Unit) { runCatching { typed.requestFocus() } }
    if (!met) Text(tr("Needed: Real-Debrid or torrents, and your Jimaku key."), color = Colors.dim, fontSize = 16.sp)
    if (said.isNotEmpty()) Text(said, color = Colors.accent, fontSize = 18.sp)
    if (met) StepFoot(tr("Continue") + " ›", focus, {
        if (said != checking) scope.launch {
            said = checking
            val g = Startup.rdCheck(settings, failed)
            if (g == RdGate.UNREACHABLE) failed++
            said = Startup.rdSay(g)
            if (g.mayFinish && Startup.jimakuRejected(settings)) said = Startup.jimakuSay()
            else if (g.mayFinish) nav.advance(Onboarding.SOURCES)
        }
    })
}

@Composable
private fun DeviceStep(settings: Settings, nav: StepNav, onLang: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val accent = remember { FocusRequester() }
    val accentHint = remember { Any() }
    TvStepHeader(nav.caption(Onboarding.DEVICE), Onboarding.label(Onboarding.DEVICE))
    MenuLanguageStep(settings, onLang)
    Box(Modifier.width(640.dp).onFocusChanged { if (it.hasFocus) Hints.focus(accentHint, HintKind.VALUE) else Hints.blur(accentHint) }) { AccentRow(settings, Modifier.focusRequester(accent)) }
    StepFoot(tr("Start watching") + " ›", focus, { nav.advance(Onboarding.DEVICE) }, { nav.advance(Onboarding.DEVICE) }, autofocus = false)
    LaunchedEffect(Unit) { runCatching { accent.requestFocus() } }
}
