package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.KeyService
import io.github.pedrubik2000.kumapie.data.RdGate
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch

@Composable
internal fun SourcesPage(library: Library, caption: String, onContinue: () -> Unit) {
    val settings = library.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var jimaku by remember { mutableStateOf(settings.jimakuKey) }
    var rd by remember { mutableStateOf(Startup.rdKey(settings.rdToken, settings.addons)) }
    var torrents by remember { mutableStateOf(settings.torrents) }
    var english by remember { mutableStateOf(settings.addons.let { it.isEmpty() || Addons.OPENSUBTITLES in it }) }
    val first = remember { rd to english }
    var said by remember { mutableStateOf("") }
    var failed by remember { mutableIntStateOf(0) }
    val checking = tr("Checking with %s…", "Real-Debrid")
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val streaming = SourcesRule.streaming(rd, torrents)
    val need = when (SourcesRule.need(rd, torrents, library.videos.tree != null, jimaku)) {
        SourcesRule.Need.SOURCE -> tr("Needed: Real-Debrid, torrents or My folder, to have videos to watch.")
        SourcesRule.Need.JIMAKU -> tr("Needed: your Jimaku API key, for the Japanese subtitles.")
        SourcesRule.Need.NONE -> ""
    }
    PageHead(caption, tr("Video sources"), tr("Real-Debrid (paid) or torrents on this device stream the files Torrentio finds; My folder plays the videos you already have; Jimaku brings the Japanese subtitles."))
    RdCodeLogin(settings, rd) { rd = it }
    TextCaps(tr("Open real-debrid.com"), { open("https://real-debrid.com/apitoken") })
    KeyField(rd, { rd = it; settings.rdToken = it }, tr("Real-Debrid token"), KeyService.REAL_DEBRID)
    Row(Modifier.fillMaxWidth().background(block(6)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(tr("Stream torrents without Real-Debrid"), color = Colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(tr("Downloads the video on this device and shares pieces with others while it plays. Your IP address is visible to them: a VPN is wise."), fontSize = 12.sp, color = Colors.dim)
        }
        LookSwitch(torrents) { torrents = !torrents; settings.streamTorrents(torrents) }
    }
    FolderRow(library.videos)
    TextCaps(tr("Open jimaku.cc"), { open("https://jimaku.cc/login") })
    KeyField(jimaku, { jimaku = it; settings.jimakuKey = it }, tr("Jimaku API key"), KeyService.JIMAKU)
    OnbCheckRow(english, tr("English under the lines: OpenSubtitles (free, no account)")) { english = it }
    val line = said.ifEmpty { need }
    if (line.isNotEmpty()) Text(line, color = if (said.isEmpty() || said == checking) Glass.dim else Colors.unknown, fontSize = 13.sp)
    StepButtons({
        if (said != checking) scope.launch {
            if (settings.addons.isEmpty() || first != (rd to english)) settings.setSources(settings.hasKitsu(), english, rd)
            if (!streaming) {
                settings.setSources(settings.hasKitsu(), english, rd)
                return@launch onContinue()
            }
            said = checking
            val g = Startup.rdCheck(settings, failed)
            if (g == RdGate.UNREACHABLE) failed++
            said = Startup.rdSay(g)
            if (g.mayFinish && Startup.jimakuRejected(settings)) said = Startup.jimakuSay()
            else if (g.mayFinish) onContinue()
        }
    }, null, enabled = need.isEmpty())
}
