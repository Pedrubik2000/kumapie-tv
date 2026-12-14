package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch

internal fun copiedSteps(get: (String) -> String?): Set<String> {
    val has = { k: String -> !get(k).isNullOrBlank() }
    return buildSet {
        if (has("anilist_token")) add("AniList")
        if (has("rd_token") || has("addons") || get(Settings.TORRENTS) == "true") add("Videos")
        if (has("jimaku_key")) add("Subtitles")
    }
}

object Setup {
    const val DONE = "desktop_setup_done"
    const val PENDING = "desktop_setup_pending"
    var open by mutableStateOf(false)

    fun due(s: Settings): Boolean {
        val p = s.prefs
        if (p.getBoolean(DONE, false)) return false
        if (p.getBoolean(PENDING, false)) return true
        val fresh = s.anilistToken.isEmpty() && LocalFiles.folder(s) == null && listOf(Settings.TORRENTS, "addons", "rd_token").none(p::contains)
        if (fresh) p.edit().putBoolean(PENDING, true).apply()
        return fresh
    }

    fun finish(s: Settings) { s.prefs.edit().putBoolean(DONE, true).apply(); open = false }
}

private val STEPS = listOf("Devices", "AniList", "Videos", "Subtitles", "Downloads")
private val ALL_SET = STEPS.size

@Composable
internal fun SetupScreen(settings: Settings, start: Int = 0, rdShowing: RdAuth.Device? = null, stage0: Int = 0, from0: String? = null, onDone: () -> Unit = { Setup.finish(settings) }) {
    var step by remember { mutableStateOf(start) }
    var stage by remember { mutableStateOf(stage0) }
    var from by remember { mutableStateOf(from0) }
    val canClose = settings.prefs.getBoolean(Setup.DONE, false)
    DisposableEffect(canClose) {
        if (canClose) keys = { e -> (e.type == KeyEventType.KeyDown && e.key == Key.Escape).also { if (it) Setup.open = false } }
        onDispose { keys = null }
    }
    var anilist by remember { mutableStateOf(settings.anilistToken.isNotEmpty()) }
    var rd by remember { mutableStateOf(RdAccount.state(settings) != RdAccount.State.OUT) }
    var torrents by remember { mutableStateOf(settings.torrents) }
    var folder by remember { mutableStateOf(LocalFiles.folder(settings)) }
    var jimaku by remember { mutableStateOf(settings.jimakuKey.isNotEmpty()) }
    var colours by remember { mutableStateOf(!settings.plainWords) }
    val copied = from?.let { copiedSteps { settings.prefs.all[it]?.toString() } }.orEmpty()
    val skipped = copied - "Videos"
    fun go(d: Int) { do step += d while (step in 1 until ALL_SET && STEPS[step] in skipped) }
    val title = listOf(listOf("Do you already use kumapie on another device?", "Pair with your other device", "Which device is the main one?")[stage], "Log in to AniList", "Where do your videos come from?", "Get Japanese subtitles", "Where do your episodes go?", "You're ready to watch.")[step]
    val sub = listOf(listOf("Pair this PC to copy your settings, cards and dictionaries.", "Open kumapie on the other device, then find it here.", "The main device is the one the others sync through.")[stage], "Your progress and scores are saved to your list. You can skip this and log in later.",
        "Tick any of them. kumapie plays the first one that has the episode.",
        "kumapie finds the Japanese lines on Jimaku. It needs your free key.",
        "Episodes copied from your other devices stay on this PC.", "Change any of this later in Settings.")[step]
    Column(Modifier.fillMaxSize().padding(horizontal = 150.dp).padding(top = 70.dp, bottom = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            STEPS.indices.forEach { i ->
                Box(Modifier.weight(1f).height(3.dp).background(if (step > i || step == ALL_SET) Look.ink else if (step == i) Look.accent else block(12)))
            }
        }
        Caps(if (step == ALL_SET) "All set" else "Step ${step + 1} of ${STEPS.size} · ${STEPS[step]}", Modifier.padding(top = 14.dp), Look.accent)
        Line(title, Look.mincho(44.sp), Modifier.padding(top = 22.dp))
        Line(sub, Look.body.copy(color = Look.muted, fontSize = 18.sp), Modifier.padding(top = 10.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.TopCenter) {
            when (step) {
                0 -> DevicesStep(stage, { stage = it }, from, { from = it; anilist = settings.anilistToken.isNotEmpty(); rd = RdAccount.state(settings) != RdAccount.State.OUT; torrents = settings.torrents; jimaku = settings.jimakuKey.isNotEmpty() }) { go(1) }
                1 -> Column(Modifier.widthIn(max = 760.dp)) { AniListRows(settings) { anilist = settings.anilistToken.isNotEmpty() } }
                2 -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if ("Videos" in copied) Line("Real-Debrid, torrents and add-ons copied from $from. The folder is per device.", Look.body.copy(color = Look.muted, fontSize = 16.sp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if ("Videos" !in copied) { RdTile(settings, rd, rdShowing) { rd = it }; TorrentTile(settings, torrents) { torrents = it } }
                        FolderTile(settings, folder) { folder = it }
                    }
                }
                3 -> Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    JimakuRows(settings) { jimaku = settings.jimakuKey.isNotEmpty() }
                    Choice("Colour words in subtitles", "Off: plain subtitles", if (colours) "On" else "Off") { colours = !colours; settings.plainWords = !colours }
                }
                4 -> DownloadsRows(settings)
                else -> Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Choice("AniList", if (anilist) "Progress and scores go to your list" else "Log in later in Settings", if ("AniList" in copied) "Copied from $from" else if (anilist) "Logged in as ${settings.anilist}" else "Skipped", null)
                    Choice("Videos", "Plays the first source that has the episode",
                        listOfNotNull("Real-Debrid".takeIf { rd }, "Torrents".takeIf { torrents }, "My folder".takeIf { folder != null }).joinToString(" · ").ifEmpty { "None yet" }.let { if ("Videos" in copied) "$it · copied from $from" else it }, null)
                    Choice("Japanese subtitles", if (jimaku) "Lines you tap to look up words" else "Add your Jimaku key later in Settings", if ("Subtitles" in copied) "Copied from $from" else if (jimaku) "Jimaku" else "Skipped", null)
                    Choice("Word colours", if (colours) "Colours by what you know" else "Plain subtitles", if (colours) "On" else "Off", null)
                    Choice("Downloads", "Saved episodes and the torrent cache", "Automatic", null)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
            if (canClose) Line("CLOSE", Look.caps(14.sp, Look.muted, true), Modifier.clicks { Setup.open = false }.padding(vertical = 10.dp))
            if (step > 0 && step < ALL_SET) Line("BACK", Look.caps(14.sp, Look.ink, true), Modifier.clicks { go(-1) }.padding(vertical = 10.dp))
            if (step == ALL_SET) Button("Start watching", primary = true, modifier = Modifier.padding(vertical = 4.dp), onClick = onDone)
            else if (step > 0) {
                if ((step == 1 && !anilist) || (step == 3 && !jimaku)) Button("Skip for now") { go(1) }
                else Button("Continue", primary = true, modifier = Modifier.padding(vertical = 4.dp)) { go(1) }
            }
        }
        if (step > 0 && DictsCopy.line.isNotEmpty()) Line(DictsCopy.line, Look.mono, Modifier.padding(top = 12.dp))
        if (step == 3 && !jimaku) Line("Without a key, streamed episodes have no Japanese lines to tap.", Look.mono, Modifier.padding(top = 12.dp))
        else if (step == 2 && !rd && !torrents && folder == null) Line("Nothing ticked: add a source in Settings before you can play.", Look.mono, Modifier.padding(top = 12.dp))
        else if (step == 2) Line("Change this later in Settings › Real-Debrid, My folder and Watching.", Look.mono, Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun RowScope.Tile(title: String, on: Boolean, tag: String? = null, text: String, foot: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f).height(330.dp).background(block(6)).drawBehind { if (on) drawRect(Look.accent, size = Size(size.width, 3.dp.toPx())) }.padding(26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Line(title, Look.body.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold), Modifier.weight(1f))
            tag?.let { Line(it, Look.mono.copy(color = Look.ink), Modifier.background(block(12)).padding(horizontal = 8.dp, vertical = 2.dp)) }
            Box(Modifier.size(22.dp).background(if (on) Look.ink else block(16)), contentAlignment = Alignment.Center) {
                if (on) BasicText("✓", style = Look.body.copy(color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            }
        }
        Line(text, Look.body.copy(color = Look.muted, fontSize = 16.sp), maxLines = 4)
        Spacer(Modifier.weight(1f))
        foot()
    }

@Composable
private fun RowScope.RdTile(settings: Settings, on: Boolean, showing: RdAuth.Device?, changed: (Boolean) -> Unit) =
    Tile("Real-Debrid", on, "optional", "Paid account. Streams any episode Torrentio finds straight away, nothing shared from this PC.") {
        RdRows(settings, tile = true, showing = showing) { changed(it != RdAccount.State.OUT) }
        if (!on && showing == null) Line("Shows a code to type on real-debrid.com", Look.mono)
    }

@Composable
private fun RowScope.TorrentTile(settings: Settings, on: Boolean, changed: (Boolean) -> Unit) =
    Tile("Torrents", on, null, "Downloads the video on this PC and shares pieces with others while it plays. Your IP address is visible to them: a VPN is wise.") {
        Button(if (on) "Turn off" else "Turn on") { settings.streamTorrents(!on); changed(!on) }
        Line("Windows asks once to allow it through its firewall.", Look.mono, maxLines = 2)
    }

@Composable
private fun RowScope.FolderTile(settings: Settings, folder: String?, changed: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    Tile("My folder", folder != null, null, "Video files you already have. Each file is matched to a show by its name.") {
        if (folder != null) Line(folder, Look.mono.copy(color = Look.ink, fontSize = 14.sp), Modifier.fillMaxWidth().background(block(8)).padding(horizontal = 14.dp, vertical = 10.dp))
        Button(if (folder == null) "Choose folder" else "Change folder") { scope.launch { chooseFolder(settings)?.let(changed) } }
        Line(if (folder == null) "Not chosen yet" else if (LocalFiles.scanning) "Looking at your files…" else "${LocalFiles.groups.sumOf { it.eps.size }} files · ${LocalFiles.groups.size.let { n -> "$n show${if (n == 1) "" else "s"}" }}", Look.mono)
    }
}

private const val MOVING = "Moving your saved episodes…"

@Composable
internal fun SavedFolderRow() {
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }
    Choice("Saved episodes", said ?: "Click to choose another folder", PcShare.root.path) {
        if (said == MOVING) return@Choice
        scope.launch {
            val picked = askFolder("Choose where saved episodes go") ?: return@launch
            said = MOVING
            said = runCatching { PcShare.useFolder(picked) }.getOrElse { "Couldn't move the episodes: ${it.message}" }
        }
    }
}

@Composable
private fun DownloadsRows(settings: Settings) {
    val store = PcShare.store
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SavedFolderRow()
        Choice("Free space", "Copies wait when less than ${ShareClient.MIN_FREE shr 30} GB is free", "${remember(PcShare.root) { store.freeBytes() } shr 30} GB", null)
        Choice("Torrent cache", "Streamed torrents use a temporary cache that kumapie clears when it starts", "Automatic", null)
        DeleteWatchedRow(settings)
    }
}
