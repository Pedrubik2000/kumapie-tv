package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr

internal fun maskKey(key: String): String = if (key.isEmpty()) "" else "••••••••" + key.takeLast(3).takeIf { key.length > 6 }.orEmpty()

@Composable
internal fun SourcesGroup(settings: Settings, first: FocusRequester) {
    var addons by remember { mutableStateOf(settings.addons) }
    var names by remember { mutableStateOf<List<String>>(emptyList()) }
    var adding by remember { mutableStateOf("") }
    val add = remember { FocusRequester() }
    LaunchedEffect(addons) { names = runCatching { Addons(addons, settings.prefs).names() }.getOrDefault(emptyList()) }
    SetNote(tr("Titles (Kitsu), links (a torrent addon with your debrid key) or subtitles (OpenSubtitles v3)."))
    addons.forEachIndexed { i, a ->
        ConfirmRow(names.getOrNull(i).orEmpty().ifEmpty { tr("(no answer)") }, Addons.base(a).substringAfter("//").substringBefore('/'), tr("Remove"), tr("Remove this addon?"), tr("Yes, remove"),
            if (i == 0) Modifier.focusRequester(first) else Modifier) {
            addons = addons - a; settings.addons = addons
            runCatching { add.requestFocus() }
        }
    }
    TextRow(tr("Add an addon"), tr("Paste an address (…/manifest.json)"), adding, { adding = it }, tr("Add"),
        Modifier.focusRequester(add).then(if (addons.isEmpty()) Modifier.focusRequester(first) else Modifier)) {
        if (adding.isNotBlank()) { addons = (addons + adding.trim()).distinct(); settings.addons = addons; adding = "" }
    }
    var torrents by remember { mutableStateOf(settings.torrents) }
    ToggleRow(tr("Stream torrents without Real-Debrid"), tr("Your IP is visible: a VPN is wise"), torrents) { torrents = !torrents }
    Debounced(torrents) { settings.streamTorrents(it); addons = settings.addons }
    PhoneRow(settings)
}

@Composable
internal fun JimakuRows(settings: Settings, onSaved: () -> Unit = {}) {
    var key by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(settings.jimakuKey) }
    val jimaku = remember { FocusRequester() }
    TextRow(tr("Jimaku key"), maskKey(saved).ifEmpty { tr("Not set: your free key from jimaku.cc") }, key, { key = it }, tr("Save"),
        Modifier.focusRequester(jimaku)) {
        if (key.isNotBlank()) { settings.jimakuKey = key.trim(); saved = settings.jimakuKey; key = ""; onSaved() }
    }
    if (saved.isNotEmpty()) ConfirmRow(tr("Forget the Jimaku key"), tr("Jimaku subtitles stop"), tr("Remove key"), tr("Remove the Jimaku key?"), tr("Yes, remove")) {
        settings.jimakuKey = ""; saved = ""; onSaved()
        runCatching { jimaku.requestFocus() }
    }
}

@Composable
internal fun TmdbRows(settings: Settings) {
    var key by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(settings.tmdbKey) }
    val tmdb = remember { FocusRequester() }
    TextRow(tr("TMDB key"), maskKey(saved).ifEmpty { tr("Not set: your free key from themoviedb.org, for show logos") }, key, { key = it }, tr("Save"),
        Modifier.focusRequester(tmdb)) {
        if (key.isNotBlank()) { settings.tmdbKey = key.trim(); saved = settings.tmdbKey; key = "" }
    }
    if (saved.isNotEmpty()) ConfirmRow(tr("Forget the TMDB key"), tr("Logos come from the addons again"), tr("Remove key"), tr("Remove the TMDB key?"), tr("Yes, remove")) {
        settings.tmdbKey = ""; saved = ""
        runCatching { tmdb.requestFocus() }
    }
}
