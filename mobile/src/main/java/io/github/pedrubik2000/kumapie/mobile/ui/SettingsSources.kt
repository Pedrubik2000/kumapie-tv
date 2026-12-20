package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.KeyService
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeleteWatched
import io.github.pedrubik2000.kumapie.lang.SeriesCharacters
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun ShowsSection(library: Library) {
    val settings = library.settings
    val app = LocalContext.current.applicationContext
    Part("AniList"); AniListSection(settings)
    Part("Home")
    BlockSwitch(tr("Blur pictures of episodes I haven't watched (no spoilers)"), { settings.blurUnwatched }) { settings.blurUnwatched = it }
    Part("Titles")
    BlockSwitch(tr("Characters of each series: faces and names, made when it first opens"), { settings.seriesCharacters }) {
        settings.seriesCharacters = it; SeriesCharacters.pruneSoon(app) }
    TmdbKey(settings)
}

@Composable
internal fun VideoSourcesSection(library: Library, learning: Set<String>) {
    val settings = library.settings
    var rd by remember { mutableStateOf(settings.rdToken) }
    var jimaku by remember { mutableStateOf(settings.jimakuKey) }
    var addons by remember { mutableStateOf(settings.addons) }
    fun save(list: List<String>) { addons = list; settings.addons = list }
    Part("Accounts and addons")
    KeyField(rd, { rd = it; settings.rdToken = it }, tr("Real-Debrid token (real-debrid.com/apitoken)"), KeyService.REAL_DEBRID)
    TorrentsSwitch(settings)
    AddonsField(addons, ::save)
    Part("Subtitle sources")
    val english = Addons.OPENSUBTITLES in addons
    key(english) {
        BlockSwitch(tr("English under the lines: OpenSubtitles (free, no account)"), { english }) {
            save(if (it) (addons + Addons.OPENSUBTITLES).distinct() else addons - Addons.OPENSUBTITLES) }
    }
    if ("ja" in learning) KeyField(jimaku, { jimaku = it; settings.jimakuKey = it }, tr("Jimaku API key (jimaku.cc > Account), Japanese subtitles"), KeyService.JIMAKU)
    Part("Files")
    FolderRow(library.videos)
    BlockSwitch(tr("Delete watched episodes a day after"), { settings.prefs.getBoolean(DeleteWatched.KEY, true) }) {
        settings.prefs.edit().putBoolean(DeleteWatched.KEY, it).apply() }
}

@Composable
private fun AddonsField(addons: List<String>, save: (List<String>) -> Unit) {
    var typed by remember { mutableStateOf("") }
    CapsLabel(tr("Stremio addons"), Modifier, Colors.dim)
    Text(tr("Paste an addon's address (…/manifest.json). One that lists titles (Kitsu) and one that gives links: a torrent addon needs your debrid key in it. A subtitle addon (OpenSubtitles v3) adds English under the lines."),
        fontSize = 13.sp, color = Colors.dim)
    addons.forEach { a ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(runCatching { java.net.URI(a.removePrefix("stremio://").let { if ("://" in it) it else "https://$it" }).host }.getOrNull() ?: a,
                modifier = Modifier.weight(1f), fontSize = 14.sp)
            TextButton(onClick = { save(addons - a) }) { Text(tr("Remove")) }
        }
    }
    LookTextField(typed, { typed = it }, placeholder = "https://…/manifest.json", singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
    LookButton(onClick = {
        if (typed.isNotBlank()) { save((addons + typed.trim()).distinct()); typed = "" }
    }) { CapsText(tr("Add")) }
}

internal fun Settings.hasKitsu() = addons.isEmpty() || Addons.KITSU in addons
