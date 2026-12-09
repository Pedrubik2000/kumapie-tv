package io.github.pedrubik2000.kumapie.mobile.ui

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

private val SAVES = setOf(Onboarding.ANILIST, Onboarding.VIDEOS, Onboarding.COLOURING)

private fun details(settings: Settings, pairing: String): Map<String, String> = buildMap {
    put(Onboarding.LANGUAGE, when (settings.menuLanguage) { "en" -> "English"; "es" -> "Español"; else -> tr("Automatic") })
    pairing.ifEmpty { MainDeviceFlow.hub(settings.prefs) }.takeIf { it.isNotEmpty() }?.let { put(Onboarding.MAIN, it) }
}

@Composable
fun OnboardingScreen(library: Library, onDone: () -> Unit) {
    val settings = library.settings
    val prefs = settings.prefs
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val ja = "ja" in settings.learning()
    val done = remember(rev) { Onboarding.done(prefs) }
    val copied = remember(rev) { Onboarding.copied(prefs) }
    val current = opened ?: Onboarding.next(done, copied, ja, phone = true) ?: Onboarding.DOWNLOADS
    val hostScope = androidx.compose.runtime.rememberCoroutineScope()
    var stepNow by remember { mutableStateOf("") }
    val flow = remember { MainDeviceFlow(prefs, LivePairing(context.applicationContext)) }
    val phase by flow.phase.collectAsState()
    val pairing = ((phase as? MainDeviceFlow.Phase.Waiting)?.hub ?: (phase as? MainDeviceFlow.Phase.Ready)?.hub)?.let { it.name.ifEmpty { it.address } }.orEmpty()
    var pcSelected by remember { mutableStateOf(false) }
    val items = remember(rev, current, pairing, pcSelected) { Onboarding.list(done, copied, ja, details(settings, pairing), current, pcSelected && current == Onboarding.MAIN, phone = true) }
    val counted = Onboarding.counted(ja, phone = true)
    SideEffect { stepNow = current }
    val caption = tr("Step %1\$d of %2\$d", counted.indexOf(current) + 1, counted.size) + " · " +
        if (current == Onboarding.MAIN) (if ((phase as? MainDeviceFlow.Phase.Pick)?.let { it.hubs.isNotEmpty() || it.pcs.isNotEmpty() } ?: (phase is MainDeviceFlow.Phase.Ready || phase is MainDeviceFlow.Phase.Waiting)) tr("Optional · saves %d steps", counted.count { it in SAVES }) else tr("Optional")) else if (current == Onboarding.DOWNLOADS) tr("Automatic") else if (items.first { it.step == current }.state == State.OPTIONAL) tr("Optional") else tr("Needed")
    val previous = items.map { it.step }.let { s -> s.getOrNull(s.indexOf(current) - 1) }
    fun go(step: String?) { opened = step; rev++ }
    fun complete(step: String) { Onboarding.markDone(prefs, step); go(null) }
    val from = MainDeviceFlow.hub(prefs).takeIf { it.isNotEmpty() }
    if (current == Onboarding.COLOURING) {
        WordColouringScreen(library, true, { go(previous) }, counted.indexOf(current) + 1, counted.size, { complete(current) }, { complete(current) })
        return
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
                    when (current) {
                        Onboarding.LANGUAGE -> LanguagePage(settings) { complete(current) }
                        Onboarding.MAIN -> MainDeviceStep(flow, hostScope, caption, Onboarding.MAIN !in done, { pcSelected = it }, onDone) { if (stepNow == Onboarding.MAIN) go(null) else rev++ }
                        Onboarding.ANILIST -> AniListPage(settings, caption, from.takeIf { Onboarding.ANILIST in copied }) { complete(current) }
                        Onboarding.POPUP -> PopupPage(caption) { complete(current) }
                        Onboarding.VIDEOS -> VideosPage(settings, caption, from.takeIf { Onboarding.VIDEOS in copied }) { complete(current) }
                        else -> DownloadsPage(library, caption) {
                            MainDeviceFlow.clear(prefs)
                            Startup.onboard(prefs)
                            onDone()
                        }
                    }
                  }
                }
                BarHost(bar, previous?.let { p -> { go(p) } })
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
                    Text((if (i.state == State.DONE || i.state == State.COPIED) "✓ " else "") + i.label, color = if (i.state == State.PC) Glass.dim else if (on) Colors.accent else Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
