package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun ReadyPage(library: Library, caption: String, ja: Boolean, onStart: (String?) -> Unit) {
    val settings = library.settings
    val context = LocalContext.current.applicationContext
    val dicts = remember { YomitanDictionaries.get(context) }
    val installed by dicts.all.collectAsState()
    val lines = Ready.lines(
        sync = DeviceSync.with(settings)?.name ?: MainDeviceFlow.hub(settings.prefs), ja = ja, plainWords = settings.plainWords,
        dictionaries = installed.let { dicts.of(Lang.JAPANESE).isNotEmpty() }, knownWords = library.languages.japanese.known.ready,
        anilist = if (settings.anilistToken.isNotEmpty()) settings.anilist else "", rd = io.github.pedrubik2000.kumapie.data.Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty(), torrents = settings.torrents,
        folder = library.videos.tree != null, jimaku = settings.jimakuKey.isNotBlank(),
    )
    val missing = lines.any { it.value == null }
    PageHead(caption, tr("Ready"), if (missing) tr("Some things are not set yet. Tap a line to set it in Settings, or start watching.") else tr("Everything is set."))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lines.forEach { l ->
            val row = Modifier.fillMaxWidth().background(block(6)).sizeIn(minHeight = 48.dp)
            Row(if (l.value == null) row.clickable { onStart(l.section) } else row, verticalAlignment = Alignment.CenterVertically) {
                Text(if (l.value == null) "!" else "✓", color = if (l.value == null) Colors.unknown else Colors.text, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp, end = 10.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(l.label, color = Colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(l.value ?: tr("Not set: open Settings"), color = if (l.value == null) Colors.unknown else Glass.dim, fontSize = 12.sp)
                }
            }
        }
    }
    StepButtons({ onStart(null) }, null, label = tr("Start watching"))
}
