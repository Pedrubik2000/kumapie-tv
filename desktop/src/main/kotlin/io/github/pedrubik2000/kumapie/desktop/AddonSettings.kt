package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import java.net.URI

internal fun Settings.setAddon(address: String, enabled: Boolean) {
    val url = address.trim()
    if (url.isNotEmpty()) addons = if (enabled) (addons + url).distinct() else addons - url
}

internal fun addonHost(address: String) = runCatching {
    val uri = URI(Addons.base(address).replace("|", "%7C"))
    uri.takeIf { it.scheme == "https" || it.scheme == "http" }?.host
}.getOrNull()

@Composable
internal fun OpenSubtitlesRow(settings: Settings) {
    var enabled by remember { mutableStateOf(Addons.OPENSUBTITLES in settings.addons) }
    Choice("OpenSubtitles", tr("English under the lines: OpenSubtitles (free, no account)"), if (enabled) tr("On") else tr("Off")) {
        settings.setAddon(Addons.OPENSUBTITLES, !enabled)
        enabled = !enabled
    }
}

@Composable
internal fun AddonsPage(settings: Settings, onBack: () -> Unit) = SubtitlePage(tr("Stremio addons"), onBack) {
    var installed by remember { mutableStateOf(settings.addons) }
    var removing by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var reset by remember { mutableIntStateOf(0) }
    var invalid by remember { mutableStateOf(false) }
    val names by produceState(emptyMap<String, String>(), installed) {
        val bases = installed.map { Addons.base(it) }.filter(String::isNotEmpty).distinct()
        value = bases.zip(Addons(installed, settings.prefs).names()).toMap()
    }
    installed.forEach { url ->
        val confirm = removing == url
        val name = names[Addons.base(url)]?.ifBlank { tr("(no answer)") } ?: "…"
        Choice(addonHost(url) ?: name, if (confirm) tr("Remove this addon?") else name,
            if (confirm) tr("Yes, remove") else tr("Remove")) {
            if (confirm) {
                settings.setAddon(url, false)
                installed = settings.addons
                removing = null
            } else removing = url
        }
    }
    Part(tr("Add an addon"))
    key(reset) {
        Field(tr("Paste an address (…/manifest.json)"), "", mask = true) { typed = it; invalid = false; removing = null }
    }
    if (invalid) Line(tr("Check the addon address."), Look.body)
    Button(tr("Add"), Modifier.padding(top = 6.dp), primary = true) {
        invalid = addonHost(typed) == null
        if (!invalid) {
            settings.setAddon(typed, true)
            installed = settings.addons
            removing = null
            typed = ""
            reset++
        }
    }
}
