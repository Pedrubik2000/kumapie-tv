package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.SimilarPick
import io.github.pedrubik2000.kumapie.data.SimilarPicks
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AloneStream
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.Tap
import io.github.pedrubik2000.kumapie.lang.WaitPick
import io.github.pedrubik2000.kumapie.lang.WaitState
import io.github.pedrubik2000.kumapie.lang.WaitWord
import io.github.pedrubik2000.kumapie.lang.WaitWords
import io.github.pedrubik2000.kumapie.lang.WordCard
import io.github.pedrubik2000.kumapie.lang.waitSummary
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.torrent.TorrentEngine
import io.github.pedrubik2000.kumapie.torrent.TorrentPhase
import io.github.pedrubik2000.kumapie.torrent.TorrentStatus
import io.github.pedrubik2000.kumapie.torrent.waitText
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.statusLabel
import io.github.pedrubik2000.kumapie.ui.wordColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROWS = 12

/**
 * "While you wait" (kumapie-tablet-tv-screens, option A): the time before a stream's video plays. The title over its
 * backdrop, the real step (a thin bar when a % exists), the user's numbers, and two tabs: the words of the episode
 * (tap = the word card; they exist once the episode is made) and "If you like %s…" (an AniList pick). Landscape:
 * the title and step left, the tabs right; portrait: a backdrop band on top, the step under it, the tabs fill the rest.
 * A failure is its message and "Back". Drawn over the player by [WatchScreen], which decides when (not under 1.5 s).
 */
@Composable
internal fun WaitPanel(library: Library, query: Map<String, String>, step: String, error: String?, playing: Boolean, torrent: Boolean,
                       detail: EpisodeDetail?, noLines: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val id = query["id"].orEmpty()
    val show = query["show"].orEmpty().ifEmpty { query["title"].orEmpty() }
    val hide = remember(id) { WaitPick.hideTitle(library.settings.blurUnwatched, library.settings.prefs.getStringSet("alone_seen", emptySet()).orEmpty(), id) }
    val episode = listOfNotNull(AloneStream.episodeNumber(id)?.let { tr("Episode %d", it) },
        query["title"]?.takeIf { it != show && it.isNotBlank() && !hide }).joinToString(" · ")
    val backdrop = remember(id) { Backdrops.saved(context, Addons.titleOf(id)) }
    val status = (if (torrent && playing) TorrentEngine.status.collectAsState().value else null) ?: TorrentStatus()
    val text = waitText(status)
    val failed = (error != null && !playing) || (torrent && status.phase == TorrentPhase.FAILED)
    val line = when {
        failed -> error ?: text.headline
        torrent && playing -> text.headline + text.detail.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
        playing -> tr("Opening the video…")
        else -> step
    }
    val fraction = if (torrent && playing && status.phase == TorrentPhase.DOWNLOADING) status.percent / 100f else null
    val words = rememberWords(library, detail)
    val counts = detail?.words?.values?.mapNotNull { WaitPick.state(it) }.orEmpty()
    var tab by remember { mutableIntStateOf(0) }
    var card by remember { mutableStateOf<WaitWord?>(null) }
    val tabs = if (hide) listOf(1) else listOf(0, 1)
    val body: @Composable (Boolean) -> Unit = { wide ->
        Tabs(tabs, tab, AloneStream.episodeNumber(id), show, words?.rows?.size, wide) { tab = it }
        if (tab == 0 && !hide) WordsTab(words, noLines, wide) { card = it } else SimilarTab(library, id, show)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = null, indication = null) {}) {
        val wide = maxWidth > maxHeight
        if (wide) {
            Backdrop(backdrop, Modifier.fillMaxSize(), Brush.horizontalGradient(0f to Color(0x33000000), 0.4f to Color(0x8C000000), 0.52f to Color.Black))
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 48.dp, end = 24.dp, bottom = 56.dp), verticalArrangement = Arrangement.Bottom) {
                    Heading(show, episode)
                    StepBlock(line, failed, fraction, counts, onBack, Modifier.padding(top = 40.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 56.dp, end = 40.dp)) { body(true) }
            }
        } else Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.3f)) {
                Backdrop(backdrop, Modifier.fillMaxSize(), Brush.verticalGradient(0f to Color(0x59000000), 0.6f to Color(0x8C000000), 1f to Color.Black))
                Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 8.dp)) { Heading(show, episode) }
            }
            StepBlock(line, failed, fraction, counts, onBack, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            Column(Modifier.weight(1f).padding(horizontal = 20.dp)) { body(false) }
        }
        CancelButton(onBack, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 8.dp))
    }
    card?.let { w -> WordSheet(library, w) { card = null } }
}

@Composable
private fun rememberWords(library: Library, detail: EpisodeDetail?): WaitWords? {
    var words by remember { mutableStateOf<WaitWords?>(null) }
    LaunchedEffect(detail) {
        val ep = detail ?: return@LaunchedEffect
        val ja = library.languages.japanese
        val picked = withContext(Dispatchers.Default) { WaitPick.pick(ep, ROWS, WaitPick.named(ja, library.yomitan)) }
        words = picked
        words = withContext(Dispatchers.Default) { WaitPick.fill(picked, ja, library.yomitan) }
    }
    return words
}

@Composable
private fun Backdrop(image: String?, modifier: Modifier, scrim: Brush) = Box(modifier) {
    if (image != null) coil3.compose.AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.5f)
    Box(Modifier.fillMaxSize().background(scrim))
}

@Composable
private fun CancelButton(onBack: () -> Unit, modifier: Modifier) = TextButton(onBack, modifier) {
    Icon(Icons.Default.Close, null, tint = Colors.text, modifier = Modifier.size(18.dp))
    Text(tr("Cancel").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
}

@Composable
private fun Heading(show: String, episode: String) {
    CapsLabel(tr("While you wait"))
    Text(show, color = Colors.text, fontFamily = jaFace(show), fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 48.sp, maxLines = 2,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    if (episode.isNotEmpty()) Text(episode, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun StepBlock(line: String, failed: Boolean, fraction: Float?, counts: List<WaitState>, onBack: () -> Unit, modifier: Modifier) = Column(modifier) {
    Text(line, color = if (failed) Colors.unknown else Colors.text, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    if (failed) Button(onBack, Modifier.padding(top = 16.dp), shape = RoundedCornerShape(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Colors.accent, contentColor = Color.Black)) { Text(tr("Back").uppercase(), fontFamily = LookFonts.caps) }
    else {
        if (fraction != null) ProgressBar(fraction, Modifier.padding(top = 10.dp).width(420.dp).fillMaxWidth())
        if (counts.isNotEmpty()) Text(buildAnnotatedString {
            listOf(WaitState.DUE to tr("due today"), WaitState.NEW to tr("new"), WaitState.MINED to tr("mined")).forEachIndexed { i, (s, label) ->
                if (i > 0) append(" · ")
                withStyle(SpanStyle(color = Colors.accent)) { append(counts.count { it == s }.toString()) }
                append(" $label")
            }
        }, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, modifier = Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun Tabs(tabs: List<Int>, on: Int, number: Int?, show: String, count: Int?, wide: Boolean, onPick: (Int) -> Unit) =
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(if (wide) 28.dp else 20.dp)) {
        tabs.forEach { t ->
            val label = if (t == 0) (if (number != null) tr("Words you'll meet in episode %d", number) else tr("Words you'll meet in this video")) + (count?.let { " $it" } ?: "")
            else tr("If you like %s…", show)
            Column(Modifier.weight(1f, fill = false).clickable { onPick(t) }) {
                CapsLabel(label, color = if (t == on) Colors.accent else Colors.dim)
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).background(if (t == on && tabs.size > 1) Colors.accent else Color.Transparent))
            }
        }
    }

@Composable
private fun WordsTab(words: WaitWords?, noLines: Boolean, wide: Boolean, onTap: (WaitWord) -> Unit) {
    val rows = words?.rows.orEmpty()
    if (rows.isEmpty()) return Text(waitSummary(words, noLines), color = Colors.dim, fontSize = 14.sp)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        rows.forEachIndexed { i, w ->
            val tone = wordColor(when (w.state) { WaitState.NEW -> "u"; WaitState.DUE -> "d"; WaitState.MINED -> "b" })
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) block(6) else Color.Transparent).clickable { onTap(w) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("%02d".format(i + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontSize = 14.sp)
                Text(w.word, color = tone, fontFamily = LookFonts.jpBig, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 1, modifier = Modifier.width(if (wide) 96.dp else 84.dp))
                if (wide) {
                    Text(w.reading, color = Colors.dim, fontSize = 15.sp, maxLines = 1, modifier = Modifier.width(110.dp))
                    Text(w.gloss, color = Colors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                } else Column(Modifier.weight(1f)) {
                    if (w.reading.isNotEmpty()) Text(w.reading, color = Colors.dim, fontSize = 12.sp, maxLines = 1)
                    Text(w.gloss, color = Colors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text(tr("Tap a word for its card"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
    }
}

/** The word card, the player's: the dictionaries' popup for the word in the line it comes from. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun WordSheet(library: Library, w: WaitWord, onDismiss: () -> Unit) = LookSheet(onDismiss, androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    val ja = library.languages.japanese
    val headwords by produceState<List<Headword>?>(null, w) {
        value = withContext(Dispatchers.Default) { runCatching { WordCard.popup(ja, Tap(w.text, w.offset, w.length, w.word), true, w.reading) }.getOrDefault(emptyList()) }
    }
    Column(Modifier.padding(horizontal = 16.dp).heightIn(max = 560.dp).navigationBarsPadding()) {
        headwords?.let { YomitanPopup(library, Lang.JAPANESE, it, onSpeak = ja::say, compact = true, fit = true) } ?: Text(tr("Looking it up…"), color = Colors.dim, fontSize = 14.sp)
    }
}

@Composable
private fun SimilarTab(library: Library, id: String, show: String) {
    val settings = library.settings
    val picks by produceState<List<SimilarPick>?>(null) { value = withContext(Dispatchers.IO) { runCatching { SimilarPicks.around(settings, id, show) }.getOrDefault(emptyList()) } }
    var index by remember { mutableIntStateOf(0) }
    val added = remember { mutableStateMapOf<Int, String>() }
    val fresh = remember { mutableStateListOf<Int>() }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = picks.orEmpty()
    val p = list.getOrNull(index) ?: return Text(if (picks == null) tr("A pick from AniList while it loads") else tr("No picks for this title"), color = Colors.dim, fontSize = 14.sp)
    val listed = added[p.id] ?: p.listed
    val meta = listOf(SimilarPicks.stats(p), p.genres.joinToString(", ")).filter { it.isNotEmpty() }
    val name = p.native.ifEmpty { p.romaji }
    Row(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        coil3.compose.AsyncImage(p.cover, null, Modifier.size(110.dp, 165.dp).background(block(6)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(name, color = Colors.text, fontFamily = jaFace(name), fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            meta.forEach { Text(it, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
            if (p.reasons.isNotEmpty()) Text(p.reasons.joinToString(" · "), color = Colors.text, fontSize = 14.sp, maxLines = 3, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    listed.isNotEmpty() -> {
                        Text("✓ " + tr("On your list · %s", statusLabel(listed)), color = Colors.due, fontSize = 14.sp)
                        if (p.id in fresh) TextButton({
                            scope.launch {
                                if (runCatching { settings.withAniList { AniList.removePlanning(it, p.id) } }.getOrNull() != null) { added[p.id] = ""; fresh.remove(p.id) }
                            }
                        }) { Text(tr("Undo").uppercase(), color = Colors.text, fontFamily = LookFonts.caps) }
                    }
                    settings.anilistToken.isNotEmpty() -> Button({
                        scope.launch {
                            val s = runCatching { settings.withAniList { SimilarPicks.addToPlanning(it, p.id) } }.getOrNull()
                            failed = s == null
                            if (s != null) { added[p.id] = s.first; if (s.second) fresh += p.id }
                        }
                    }, shape = RoundedCornerShape(0.dp), colors = ButtonDefaults.buttonColors(containerColor = Colors.accent, contentColor = Color.Black)) {
                        Text("＋ " + tr("Plan to watch").uppercase(), fontFamily = LookFonts.caps)
                    }
                }
                if (list.size > 1) TextButton({ index = (index + 1) % list.size; failed = false }) {
                    Text(tr("next pick").uppercase(), color = Colors.dim, fontFamily = LookFonts.caps)
                }
            }
            if (failed) Text(tr("Couldn't add it"), color = Colors.unknown, fontSize = 14.sp)
        }
    }
}
