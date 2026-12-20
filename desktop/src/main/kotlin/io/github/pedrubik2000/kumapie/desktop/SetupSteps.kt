package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.ShareClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal data class SetupFacts(
    val dictionaries: Boolean = false, val splitter: Boolean = false, val anilist: Boolean = false,
    val rd: Boolean = false, val torrents: Boolean = false, val folder: Boolean = false, val jimaku: Boolean = false,
) {
    val streaming get() = rd || torrents
}

internal fun canContinue(step: String, f: SetupFacts) = when (step) {
    Onboarding.LOOKUP -> f.dictionaries && f.splitter
    Onboarding.SHOWS -> f.anilist
    Onboarding.SOURCES -> (f.streaming || f.folder) && (!f.streaming || f.jimaku)
    else -> true
}

internal fun missing(step: String, f: SetupFacts): String = when {
    step == Onboarding.LOOKUP && !f.dictionaries -> tr("Download the dictionaries to go on.")
    step == Onboarding.LOOKUP -> tr("The word splitter has to finish downloading to go on.")
    step == Onboarding.SHOWS -> tr("Log in to AniList to go on.")
    step == Onboarding.SOURCES && !(f.streaming || f.folder) -> tr("Choose at least one source to go on.")
    else -> tr("Add your Jimaku key to go on.")
}

internal fun lowSpace(freeBytes: Long) = freeBytes < ShareClient.MIN_FREE * 2

object SetupDicts {
    var busy by mutableStateOf(false)
    var said by mutableStateOf("")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun download() {
        if (busy) return
        busy = true
        said = ""
        scope.launch {
            said = runCatching { PcDicts.yomitan.installRecommended(Lang.JAPANESE) { said = it }.joinToString("\n") }.getOrElse { it.message.orEmpty() }
            busy = false
        }
    }
}

@Composable
internal fun lookupFacts(): Pair<Boolean, Boolean> {
    val all by PcDicts.yomitan.all.collectAsState()
    val installed = all.any { it.lang == Lang.JAPANESE.code && it.enabled }
    val splitting = Japanese.status?.takeIf { !it.startsWith("Couldn't") } != null
    return (installed || SetupDicts.busy || DictsCopy.active) to (Japanese.model.splitterReady || splitting)
}

@Composable
internal fun LookupStep() {
    val all by PcDicts.yomitan.all.collectAsState()
    val mine = all.filter { it.lang == Lang.JAPANESE.code && it.enabled }
    LaunchedEffect(Unit) { if (System.getProperty("kumapie.shot") == null) Japanese.fetchInBackground() }
    val working = SetupDicts.busy || DictsCopy.active
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        mine.forEach { Choice(it.title, it.kinds, tr("Installed"), null) }
        if (mine.isEmpty()) Choice(tr("Dictionaries"), tr("The meanings you see when you tap a word"), if (working) tr("Downloading…") else tr("None yet"), null)
        val splitter = Japanese.status
        Choice(tr("Word splitter"), tr("Cuts Japanese lines into words"), if (Japanese.model.splitterReady) tr("Installed") else splitter ?: tr("Waiting"), null)
        if (mine.isEmpty() && !working) Row(Modifier.padding(top = 14.dp)) { Button(tr("Download the recommended Japanese dictionaries"), primary = true) { SetupDicts.download() } }
        if (SetupDicts.said.isNotEmpty()) Line(SetupDicts.said, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp), maxLines = 4)
    }
}

@Composable
internal fun WatchingStep(settings: Settings) {
    var colours by remember { mutableStateOf(!settings.plainWords) }
    Column(Modifier.widthIn(max = 760.dp)) {
        Choice(tr("Colour words in subtitles"), tr("Off: plain subtitles"), if (colours) tr("On") else tr("Off")) { colours = !colours; settings.plainWords = !colours }
    }
}

@Composable
internal fun ReviewStep(settings: Settings) {
    val imported = KnownSources.imported.size
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Choice(tr("Jiten"), tr("Words you marked as known on Jiten"), if (settings.prefs.contains(KnownSources.JITEN_KEY)) tr("Chosen") else tr("Not set"), null)
        Choice(tr("Known words list"), tr("A file of words you know"), if (imported > 0) tr("%d words", imported) else tr("None"), null)
        Choice(tr("Count words from Anki"), tr("Reads decks from Anki on this PC"), if (settings.prefs.getBoolean(KnownSources.ANKI_ON, false)) tr("On") else tr("Off"), null)
        Line(tr("Change these in Settings › Review."), Look.mono, Modifier.padding(start = 20.dp, top = 8.dp))
    }
}

@Composable
internal fun MenuLanguageRow(settings: Settings) {
    val menus = listOf("" to tr("Windows' language"), "en" to "English", "es" to "Español")
    var menu by remember { mutableStateOf(settings.menuLanguage) }
    Choice(tr("Menu language"), tr("Language of the menus"), (menus.firstOrNull { it.first == menu } ?: menus[0]).second) {
        menu = menus[(menus.indexOfFirst { it.first == menu } + 1) % menus.size].first
        settings.menuLanguage = menu
    }
}

@Composable
internal fun DeviceStep(settings: Settings) {
    val free = remember(PcShare.root) { PcShare.store.freeBytes() }
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MenuLanguageRow(settings)
        AccentRow(settings)
        SavedFolderRow()
        if (lowSpace(free)) {
            Choice(tr("Free space"), tr("Copies wait when less than %d GB is free", ShareClient.MIN_FREE shr 30), "${free shr 30} GB", null)
            Choice(tr("Torrent cache"), tr("Streamed torrents use a temporary cache that kumapie clears when it starts"), tr("Automatic"), null)
        }
    }
}
