package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.statusLabel
import io.github.pedrubik2000.kumapie.ui.wordColor
import androidx.compose.ui.graphics.asImageBitmap
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROWS = 12
private const val TICK_MS = 100L
private const val ART_PX = 1920
private val TRACK = Color(0xD9F2F2EF)
private val TAG_W = 64.dp

@Composable
internal fun WaitPanel(library: Library, query: Map<String, String>, rows: () -> List<WaitRow>, failure: String?,
                       detail: EpisodeDetail?, noLines: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val id = query["id"].orEmpty()
    val show = query["show"].orEmpty().ifEmpty { query["title"].orEmpty() }
    val hide = remember(id) { WaitPick.hideTitle(library.settings.blurUnwatched, library.settings.prefs.getStringSet(io.github.pedrubik2000.kumapie.data.StreamKeys.SEEN, emptySet()).orEmpty(), id) }
    val episode = listOfNotNull(AloneStream.episodeNumber(id)?.let { tr("Episode %d", it) },
        query["title"]?.takeIf { it != show && it.isNotBlank() && !hide }).joinToString(" · ")
    val backdrop = io.github.pedrubik2000.kumapie.ui.PicturePreview.of(Addons.titleOf(id)) ?: remember(id) { Backdrops.saved(context, Addons.titleOf(id)) }
    val tick by produceState(0L) { while (true) { delay(TICK_MS); value++ } }
    val steps = remember(tick, rows) { rows() }
    val now = steps.firstOrNull { it.active }?.label
    val words = rememberWords(library, detail)
    val counts = detail?.words?.values?.mapNotNull { WaitPick.state(it) }.orEmpty()
    var tab by remember { mutableIntStateOf(0) }
    var card by remember { mutableStateOf<WaitWord?>(null) }
    val tabs = if (hide) listOf(1) else listOf(0, 1)
    val body: @Composable () -> Unit = {
        Tabs(tabs, tab, AloneStream.episodeNumber(id), show, words?.rows?.size) { tab = it }
        if (tab == 0 && !hide) WordsTab(words, noLines) { card = it } else SimilarTab(library, id, show)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = null, indication = null) {}) {
        val wide = maxWidth > maxHeight
        val aspect = maxWidth.value / maxHeight.value
        if (wide) {
            FocusedArt(backdrop, aspect, true, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color(0x1A000000), 0.64f to Color(0xA6000000), 1f to Color(0xBF000000))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), 0.15f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color(0xC0000000))))
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(2f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(start = 48.dp, end = 32.dp, bottom = 48.dp), verticalArrangement = Arrangement.Bottom) {
                    Heading(show, episode)
                    Status(now, failure, counts, Modifier.padding(top = 20.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(start = 8.dp, end = 40.dp, top = 40.dp)) {
                    StepList(steps, failure, onBack)
                    Spacer(Modifier.height(40.dp))
                    Column(Modifier.weight(1f)) { body() }
                }
            }
        } else Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.3f)) {
                FocusedArt(backdrop, aspect / 0.3f, false, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x59000000), 0.5f to Color.Transparent, 1f to Color.Black)))
                Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 8.dp)) { Column { Heading(show, episode) } }
            }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { StepList(steps, failure, onBack) }
            Column(Modifier.weight(1f).padding(horizontal = 20.dp)) { body() }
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
private fun FocusedArt(image: String?, aspect: Float, panel: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val art by produceState<Pair<androidx.compose.ui.graphics.ImageBitmap, ArtFocus.Bias>?>(null, image, panel) {
        if (image == null) return@produceState
        val request = coil3.request.ImageRequest.Builder(context).data(image).size(ART_PX).precision(coil3.size.Precision.INEXACT).allowHardware(false).build()
        val done = coil3.SingletonImageLoader.get(context).execute(request) as? coil3.request.SuccessResult ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val bitmap = done.image.toBitmap()
            val h = maxOf(1, bitmap.height * ArtFocus.SIDE / bitmap.width)
            val small = android.graphics.Bitmap.createScaledBitmap(bitmap, ArtFocus.SIDE, h, true)
            val pixels = IntArray(ArtFocus.SIDE * h).also { small.getPixels(it, 0, ArtFocus.SIDE, 0, 0, ArtFocus.SIDE, h) }
            bitmap.asImageBitmap() to ArtFocus.bias(pixels, ArtFocus.SIDE, h, aspect, panel)
        }
    }
    val (bitmap, bias) = art ?: return Box(modifier)
    androidx.compose.foundation.Image(bitmap, null, modifier, alignment = androidx.compose.ui.BiasAlignment(bias.x * 2 - 1, bias.y * 2 - 1), contentScale = ContentScale.Crop)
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
private fun Status(now: String?, failure: String?, counts: List<WaitState>, modifier: Modifier) = Column(modifier) {
    val line = failure ?: now?.let { "$it…" }
    if (line != null) Text(line, color = if (failure != null) Colors.unknown else Colors.text, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (failure == null && counts.isNotEmpty()) Text(buildAnnotatedString {
        listOf(WaitState.DUE to tr("due today"), WaitState.NEW to tr("new"), WaitState.MINED to tr("mined")).forEachIndexed { i, (s, label) ->
            if (i > 0) append(" · ")
            withStyle(SpanStyle(color = Colors.accent)) { append(counts.count { it == s }.toString()) }
            append(" $label")
        }
    }, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun StepList(steps: List<WaitRow>, failure: String?, onBack: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    steps.forEach { r ->
        val stuck = failure != null && r.active
        Column {
            Text(r.label, color = if (stuck) Colors.unknown else if (r.done || r.active) Colors.text else Colors.dim, fontSize = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = TAG_W))
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(10.dp).background(TRACK)) {
                    Box(Modifier.fillMaxWidth(r.fill.coerceIn(0f, 1f)).fillMaxHeight().background(Colors.accent))
                }
                Box(Modifier.width(TAG_W), contentAlignment = Alignment.CenterEnd) {
                    when {
                        r.done -> Icon(Icons.Default.Check, null, tint = Colors.text, modifier = Modifier.size(24.dp))
                        stuck -> Unit
                        r.real -> Text("${(r.fill * 100).toInt()}%", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp)
                        r.active -> r.leftMs?.let { Text("~${(it + 999) / 1000} s", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp) }
                    }
                }
            }
        }
    }
    if (failure != null) {
        Text(failure, color = Colors.unknown, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Button(onBack, shape = RoundedCornerShape(0.dp), colors = ButtonDefaults.buttonColors(containerColor = Colors.accent, contentColor = Color.Black)) {
            Text(tr("Back").uppercase(), fontFamily = LookFonts.caps)
        }
    }
}

@Composable
private fun Tabs(tabs: List<Int>, on: Int, number: Int?, show: String, count: Int?, onPick: (Int) -> Unit) =
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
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
private fun WordsTab(words: WaitWords?, noLines: Boolean, onTap: (WaitWord) -> Unit) {
    val rows = words?.rows.orEmpty()
    if (rows.isEmpty()) return Text(waitSummary(words, noLines), color = Colors.dim, fontSize = 14.sp)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        rows.forEachIndexed { i, w ->
            val tone = wordColor(when (w.state) { WaitState.NEW -> "u"; WaitState.DUE -> "d"; WaitState.MINED -> "b" })
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) block(6) else Color.Transparent).clickable { onTap(w) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("%02d".format(i + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontSize = 14.sp)
                Text(w.word, color = tone, fontFamily = LookFonts.jpBig, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 1, modifier = Modifier.width(84.dp))
                Column(Modifier.weight(1f)) {
                    if (w.reading.isNotEmpty()) Text(w.reading, color = Colors.dim, fontSize = 12.sp, maxLines = 1)
                    Text(w.gloss, color = Colors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text(tr("Tap a word for its card"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
    }
}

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
    Row(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        coil3.compose.AsyncImage(p.cover, null, Modifier.size(96.dp, 144.dp).background(block(6)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(name, color = Colors.text, fontFamily = jaFace(name), fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            meta.forEach { Text(it, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
            if (p.reasons.isNotEmpty()) Text(p.reasons.joinToString(" · "), color = Colors.text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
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
