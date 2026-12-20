package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.lang.CopiedList
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Onboarding.State
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.LivePairing
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

private fun details(settings: Settings, pairing: String): Map<String, String> = buildMap {
    pairing.ifEmpty { MainDeviceFlow.hub(settings.prefs) }.takeIf { it.isNotEmpty() }?.let { put(Onboarding.SYNC, it) }
    put(Onboarding.WATCHING, if (settings.plainWords) tr("Plain subtitles") else tr("Colours on"))
    if (settings.anilistToken.isNotEmpty()) put(Onboarding.SHOWS, settings.anilist)
    val sources = listOfNotNull("Real-Debrid".takeIf { settings.rdToken.isNotBlank() }, tr("Torrents").takeIf { settings.torrents })
    if (sources.isNotEmpty()) put(Onboarding.SOURCES, sources.joinToString(" + "))
}

@Composable
fun OnboardingScreen(library: Library, onDone: (String?) -> Unit) {
    val settings = library.settings
    val prefs = settings.prefs
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var opened by rememberSaveable { mutableStateOf<String?>(if (SetupAgain.active.value) Onboarding.SYNC else null) }
    var ready by rememberSaveable { mutableStateOf(false) }
    val ja = "ja" in settings.learning()
    val done = remember(rev) { Onboarding.done(prefs) }
    val copied = remember(rev) { Onboarding.copied(prefs) }
    val current = opened ?: Onboarding.next(done, ja) ?: Onboarding.DEVICE
    val hostScope = androidx.compose.runtime.rememberCoroutineScope()
    var stepNow by remember { mutableStateOf("") }
    val flow = remember { MainDeviceFlow(prefs, LivePairing(context.applicationContext)) }
    val phase by flow.phase.collectAsState()
    val pairing = ((phase as? MainDeviceFlow.Phase.Waiting)?.hub ?: (phase as? MainDeviceFlow.Phase.Ready)?.hub)?.let { it.name.ifEmpty { it.address } }.orEmpty()
    val items = remember(rev, current, pairing) { Onboarding.list(done, copied, ja, details(settings, pairing), current, MainDeviceFlow.hub(prefs)) }
    val counted = Onboarding.counted(ja)
    SideEffect { stepNow = current }
    val caption = tr("Step %1\$d of %2\$d", counted.indexOf(current) + 1, counted.size) + " · " + if (current in Onboarding.FORCED) tr("Needed") else tr("Optional")
    val previous = items.map { it.step }.let { s -> s.getOrNull(s.indexOf(current) - 1) }
    fun go(step: String?) { opened = step; rev++ }
    androidx.activity.compose.BackHandler(enabled = ready || previous != null) { if (ready) ready = false else go(previous) }
    fun complete(step: String) { Onboarding.markDone(prefs, step); go(null) }
    fun finish() {
        Onboarding.markDone(prefs, Onboarding.DEVICE)
        if (Onboarding.next(Onboarding.done(prefs), ja) != null) return go(null)
        ready = true
    }
    fun start(section: String?) {
        MainDeviceFlow.clear(prefs)
        CopiedList.clear(prefs)
        Startup.onboard(prefs)
        onDone(section)
    }
    Scaffold { pad ->
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
            val wide = maxWidth >= 840.dp && maxHeight >= 600.dp
            val bar = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
            val body: @Composable () -> Unit = {
                Column(Modifier.fillMaxSize().imePadding()) {
                val scroll = rememberScrollState()
                Column(Modifier.weight(1f).fadeTop(16.dp, scroll).verticalScroll(scroll).padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                  CompositionLocalProvider(LocalStepBar provides bar) {
                    if (ready) ReadyPage(library, "", ja) { start(it) } else when (current) {
                        Onboarding.SYNC -> MainDeviceStep(flow, settings, hostScope, caption, Onboarding.SYNC !in done) { if (stepNow == Onboarding.SYNC) go(null) else rev++ }
                        Onboarding.WATCHING -> WatchingPage(library, caption, { complete(current) }) { complete(current) }
                        Onboarding.LOOKUP -> LookupPage(caption) { complete(current) }
                        Onboarding.REVIEW -> ReviewPage(library, caption, { complete(current) }) { complete(current) }
                        Onboarding.SHOWS -> ShowsPage(settings, caption) { complete(current) }
                        Onboarding.SOURCES -> SourcesPage(library, caption) { complete(current) }
                        else -> DevicePage(caption, { MenuLanguage(settings); AccentPicker(settings) }) { finish() }
                    }
                  }
                }
                BarHost(bar, if (ready) ({ ready = false }) else previous?.let { p -> { go(p) } })
                }
            }
            val open = { step: String -> items.first { it.step == step }.state.let { if (it == State.DONE || it == State.COPIED) go(step) } }
            if (wide) Row(Modifier.fillMaxSize()) {
                SideList(items, current, open)
                body()
            } else Column(Modifier.fillMaxSize()) {
                Segments(items, current, open)
                body()
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun BarHost(bar: MutableState<(@Composable () -> Unit)?>, back: (() -> Unit)?) {
    if (bar.value == null && back == null) return
    FlowRow(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp), verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.SpaceBetween) {
        if (back != null) TextCaps(tr("Back"), back, Modifier.align(Alignment.CenterVertically).sizeIn(minHeight = 48.dp))
        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { bar.value?.invoke() }
    }
}

@Composable
private fun SideList(items: List<Onboarding.Item>, current: String, open: (String) -> Unit) {
    Column(Modifier.width(300.dp).fillMaxHeight().background(Color.Black).verticalScroll(rememberScrollState()).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CapsLabel(tr("Setup"), Modifier.padding(start = 18.dp, top = 10.dp, bottom = 10.dp))
        items.forEach { i ->
            val on = i.step == current
            Row(Modifier.fillMaxWidth().clickable { open(i.step) }) {
                Box(Modifier.width(3.dp).height(56.dp).background(if (on) Colors.accent else Color.Transparent))
                Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                    Text((if (i.state == State.DONE || i.state == State.COPIED) "✓ " else "") + i.label, color = if (on) Colors.accent else Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(i.sub, color = Glass.dim, fontSize = 12.sp, fontFamily = LookFonts.mono)
                }
            }
        }
    }
}

@Composable
private fun Segments(items: List<Onboarding.Item>, current: String, open: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { i ->
            val colour = when {
                i.step == current -> Colors.accent
                i.state == State.DONE || i.state == State.COPIED -> Colors.text
                else -> block(12)
            }
            Box(Modifier.weight(1f).height(48.dp).clickable { open(i.step) }, contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth().height(3.dp).background(colour)) }
        }
    }
}
