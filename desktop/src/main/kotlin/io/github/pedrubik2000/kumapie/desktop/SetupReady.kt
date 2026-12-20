package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kumahub.srs.PeerSync

@Composable
internal fun ReadyStep(settings: Settings, f: SetupFacts, colours: Boolean, from: String?, open: (String) -> Unit) {
    val copied = Onboarding.copied(settings.prefs)
    val known = settings.prefs.contains(KnownSources.JITEN_KEY) || KnownSources.imported.isNotEmpty() || settings.prefs.getBoolean(KnownSources.ANKI_ON, false) || CardsTo.anki
    val main = PcHub.on || PcSync.peer.paired()
    val sources = listOfNotNull("Real-Debrid".takeIf { f.rd }, tr("Torrents").takeIf { f.torrents }, tr("My folder").takeIf { f.folder }).joinToString(" · ")
    @Composable fun row(label: String, hint: String, ok: String?, section: String, miss: String) =
        Choice(label, hint, ok ?: miss, if (ok == null) ({ open(section) }) else null)
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        row(tr("Main device"), tr("The device the others sync through"),
            (if (PcHub.on) tr("This PC") else PcSync.prefsForHub.get(PeerSync.NAME) ?: from ?: tr("Paired")).takeIf { main }, "sync", tr("Not set"))
        row(tr("Word colours"), tr("Colours by what you know"), tr("On").takeIf { colours }, "watching", tr("Off"))
        row(tr("Dictionaries"), tr("The meanings you see when you tap a word"), tr("Installed").takeIf { f.dictionaries && f.splitter }, "lookup", tr("Missing"))
        row(tr("Known words"), tr("Words that stay uncoloured"), tr("Set").takeIf { known }, "review", tr("Not set"))
        row("AniList", tr("Progress and scores go to your list"), if (f.anilist) tr("Logged in as %s", settings.anilist) else null, "shows", tr("Not logged in"))
        row(tr("Video sources"), tr("Plays the first source that has the episode"),
            sources.takeIf { it.isNotEmpty() }?.let { if (Onboarding.SOURCES in copied && from != null) tr("%1\$s · copied from %2\$s", it, from) else it }, "sources", tr("None yet"))
        row("Jimaku", tr("Lines you tap to look up words"), (if (f.jimaku) "Jimaku" else tr("Not needed")).takeIf { f.jimaku || !f.streaming }, "sources", tr("Missing"))
    }
}
