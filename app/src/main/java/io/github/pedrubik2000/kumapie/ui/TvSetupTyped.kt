package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.width
import androidx.tv.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.launch

@Composable
internal fun TypedAniList(settings: Settings, modifier: Modifier = Modifier, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var said by remember { mutableStateOf("") }
    TextRow(tr("Or type your AniList token"), tr("With the remote, if your phone can't open the page"), token, { token = it }, tr("Log in"), modifier) {
        val t = token.trim()
        if (t.isNotEmpty()) scope.launch {
            said = runCatching { settings.logInAniList(t) }.fold({ token = ""; onSaved(); "" }, { tr("That token didn't work. Check it and try again.") })
        }
    }
    if (said.isNotEmpty()) Text(said, color = Colors.accent, fontSize = 16.sp)
}

@Composable
internal fun TypedSources(settings: Settings, modifier: Modifier = Modifier, onSaved: () -> Unit) {
    var rd by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(settings.rdToken) }
    var torrents by remember { mutableStateOf(settings.torrents) }
    RdLoginRow(settings, saved, modifier, onSaved = { saved = settings.rdToken; onSaved() })
    TextRow(tr("Real-Debrid token"), maskKey(saved).ifEmpty { tr("Or type it with the remote") }, rd, { rd = it }, tr("Save")) {
        if (rd.isNotBlank()) {
            settings.setSources(kitsu = settings.addons.isEmpty() || Addons.KITSU in settings.addons,
                english = Addons.OPENSUBTITLES in settings.addons, rd = rd.trim())
            saved = settings.rdToken; rd = ""; onSaved()
        }
    }
    ToggleRow(tr("Stream torrents without Real-Debrid"), tr("Your IP is visible: a VPN is wise"), torrents) {
        torrents = !torrents; settings.streamTorrents(torrents); onSaved()
    }
    SetNote(tr("My folder: Android asks once to read your videos, only for the folder you choose."))
    VideoFolderRow(settings, onSaved)
    JimakuRows(settings, onSaved)
}

@Composable
internal fun MenuLanguageStep(settings: Settings, onLang: (String) -> Unit) {
    var lang by remember { mutableStateOf(settings.menuLanguage) }
    val menus = listOf("" to tr("The TV's language"), "en" to "English", "es" to "Español")
    StepRow(tr("Menu language"), (menus.firstOrNull { it.first == lang } ?: menus[0]).second, Modifier.width(640.dp), onStep = { by ->
        val code = menus[(menus.indexOfFirst { it.first == lang }.coerceAtLeast(0) + by).mod(menus.size)].first
        lang = code
        settings.menuLanguage = code
        if (code.isNotEmpty()) settings.speaks = code
        onLang(code)
    }, onLeave = {}, valueMax = 240.dp, wrap = true)
}
