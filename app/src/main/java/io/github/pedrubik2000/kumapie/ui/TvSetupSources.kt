package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.RdGate
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.launch

internal fun streaming(rd: Boolean, torrents: Boolean) = rd || torrents

internal fun sourcesMet(rd: Boolean, torrents: Boolean, folder: Boolean, jimaku: Boolean) =
    (rd || torrents || folder) && (!streaming(rd, torrents) || jimaku)

internal fun sourcesMet(settings: Settings) = sourcesMet(
    Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty(), settings.torrents, videoFolder(settings) != null, settings.jimakuKey.isNotBlank())

@Composable
internal fun SourcesStep(settings: Settings, nav: StepNav) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var said by remember { mutableStateOf("") }
    var failed by remember { mutableIntStateOf(0) }
    val checking = tr("Checking with %s…", "Real-Debrid")
    TvStepHeader(nav.caption(Onboarding.SOURCES), Onboarding.label(Onboarding.SOURCES),
        tr("Real-Debrid (paid), torrents on this device or your own folder give the videos; Jimaku brings the Japanese subtitles."))
    var met by remember { mutableStateOf(sourcesMet(settings)) }
    val saved = { said = ""; met = sourcesMet(settings) }
    PhonePage(settings, SetupPart.KEYS, onSaved = saved, heading = false)
    val typed = remember { FocusRequester() }
    TypedSources(settings, Modifier.focusRequester(typed), saved)
    if (!met) LaunchedEffect(Unit) { runCatching { typed.requestFocus() } }
    if (!met) Text(tr("Needed: Real-Debrid, torrents or My folder, and your Jimaku key when you stream."), color = Colors.dim, fontSize = 16.sp)
    if (said.isNotEmpty()) Text(said, color = Colors.accent, fontSize = 18.sp)
    if (met) StepFoot(tr("Continue") + " ›", focus, {
        if (said != checking) scope.launch {
            val streams = streaming(Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty(), settings.torrents)
            val g = if (streams) { said = checking; Startup.rdCheck(settings, failed) } else RdGate.OK
            if (g == RdGate.UNREACHABLE) failed++
            said = if (streams) Startup.rdSay(g) else ""
            if (g.mayFinish && Startup.jimakuRejected(settings)) said = Startup.jimakuSay()
            else if (g.mayFinish) nav.advance(Onboarding.SOURCES)
        }
    })
}
