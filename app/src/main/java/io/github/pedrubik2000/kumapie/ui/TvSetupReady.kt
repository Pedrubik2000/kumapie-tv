package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice

internal data class ReadyLine(val label: String, val ok: Boolean, val value: String, val cat: SettingsCat)

internal data class ReadyFacts(
    val peer: String?, val colours: Boolean, val dictionaries: Boolean, val knownWords: Boolean,
    val anilist: String?, val sources: List<String>, val jimaku: Boolean, val streaming: Boolean = true,
)

internal fun readyLines(f: ReadyFacts): List<ReadyLine> = listOf(
    ReadyLine(tr("Sync"), true, if (f.peer != null) tr("Paired with %s", f.peer) else tr("This is my first device"), SettingsCat.SYNC),
    ReadyLine(tr("Word colouring"), f.colours, if (f.colours) tr("Colours on") else tr("Off: plain subtitles"), SettingsCat.WATCHING),
    ReadyLine(tr("Dictionaries"), f.dictionaries, if (f.dictionaries) tr("Installed") else tr("Not installed yet"), SettingsCat.LOOKUP),
    ReadyLine(tr("Known words"), f.knownWords, if (f.knownWords) tr("Set") else tr("None yet"), SettingsCat.REVIEW),
    ReadyLine(tr("AniList"), f.anilist != null, f.anilist?.ifBlank { tr("Logged in") } ?: tr("Not logged in"), SettingsCat.SHOWS),
    ReadyLine(tr("Video sources"), f.sources.isNotEmpty(), if (f.sources.isEmpty()) tr("None yet") else f.sources.joinToString(", "), SettingsCat.SOURCES),
    ReadyLine(tr("Jimaku key"), f.jimaku || !f.streaming, if (f.jimaku) tr("Set") else if (!f.streaming) tr("Not needed") else tr("Not set"), SettingsCat.SOURCES),
)

internal fun readyFacts(settings: Settings, dictionaries: Boolean, knownWords: Boolean) = ReadyFacts(
    ColourDevice.peerName(settings), !settings.plainWords, dictionaries, knownWords,
    if (settings.anilistToken.isBlank()) null else settings.anilist,
    listOfNotNull("Real-Debrid".takeIf { Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty() }, tr("Torrents").takeIf { settings.torrents },
        tr("My folder").takeIf { videoFolder(settings) != null }),
    settings.jimakuKey.isNotBlank(),
    settings.torrents || Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty(),
)

@Composable
internal fun ReadyStep(settings: Settings, back: SettingsCat?, onStart: () -> Unit, onSettings: (SettingsCat) -> Unit) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val language = remember { tvLanguages(context, settings).japanese }
    val lines = readyLines(readyFacts(settings, TvMining.yomitan.of(Lang.JAPANESE).isNotEmpty(),
        language.known.importedCount() > 0 || language.known.elsewhereAnki.isNotEmpty() || language.known.ready || language.known.ankiWords.isNotEmpty()))
    val missing = lines.count { !it.ok }
    val link = remember { FocusRequester() }
    val backTo = lines.firstOrNull { !it.ok && it.cat == back }
    TvStepHeader(null, tr("Ready"), if (missing == 0) tr("Everything is set.") else tr("What is set, and what is still missing. Missing parts can wait: they are all in Settings."))
    lines.forEach { l ->
        if (l.ok) Text("✓ ${l.label}: ${l.value}", color = Colors.text, fontSize = 18.sp)
        else TvLink("· ${l.label}: ${l.value}. " + tr("Open Settings"), if (l === backTo) Modifier.focusRequester(link) else Modifier, onClick = { onSettings(l.cat) })
    }
    StepFoot(tr("Start watching") + " ›", focus, onStart, autofocus = backTo == null)
    if (backTo != null) LaunchedEffect(Unit) { runCatching { link.requestFocus() } }
}

internal object SetupAgain {
    var pending by mutableStateOf(false)
}
