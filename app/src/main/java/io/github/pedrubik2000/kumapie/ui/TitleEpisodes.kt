package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.partway
import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONObject

private val TILE_WIDTH = 200.dp
private val STILL_ORIGIN = TransformOrigin(0f, 0f)
private val LENGTH = Regex("""^\s*(\d+)(?:\s*min\w*)?\s*$""", RegexOption.IGNORE_CASE)

private class TileLook(val watched: Boolean, val fraction: Float?, val tag: Boolean, val blurred: Boolean, val index: Int? = null, val sub: String = "", val badge: String? = null)

private fun lengthText(runtime: String): String? = LENGTH.find(runtime)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..600 }?.let { tr("%d min", it) }

@Composable
internal fun EpisodeRow(page: TitlePage, blur: Boolean, focus: TitleFocus, onPlay: (JSONObject?) -> Unit, onMark: (JSONObject) -> Unit, modifier: Modifier, peer: Map<String, io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta> = emptyMap()) {
    val eps = page.episodes
    val next = page.next
    val at = remember(eps, next?.optString("id")) { eps.indexOf(next).coerceAtLeast(0) }
    val title = page.shown
    val length = lengthText(title.runtime)
    val resuming = page.resuming?.takeIf { partway(it.resume, it.duration) }
    val list = rememberLazyListState(at)
    val dim = remember { RowDim() }
    var rowFocused by remember { mutableStateOf(false) }
    LaunchedEffect(at) { if (!rowFocused) list.scrollToItem(at) }
    Column(modifier) {
        Row(Modifier.padding(start = RAIL), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Caps(tr("Episodes"), color = Colors.text, fontSize = 20.sp)
            if (eps.isNotEmpty()) Text("${eps.size}", color = Arcade.accent, fontFamily = LookFonts.mono, fontSize = 14.sp)
            if (blur) Text(tr("No spoilers on"), color = Colors.dim, fontFamily = LookFonts.ui, fontSize = 14.sp)
        }
        LazyRow(state = list, modifier = Modifier.padding(start = RAIL - 8.dp).onFocusChanged { rowFocused = it.hasFocus }.focusRequester(focus.row).focusRestorer(focus.episodes), horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(start = 8.dp, end = 32.dp, top = 10.dp, bottom = 8.dp)) {
            if (eps.isEmpty()) item {
                EpisodeTile(title.background.ifEmpty { title.poster }, tr("Watch"), factLine(tr("Watch"), title.year.ifEmpty { null }, length),
                    TileLook(false, null, false, false), dim, focusEpisode(focus, true).hint(HintKind.PLAY), null) { onPlay(null) }
            }
            itemsIndexed(eps, key = { _, e -> e.getString("id") }) { i, e ->
                val watched = e.optBoolean("watched")
                val going = resuming?.takeIf { it.id == e.optString("id") && !watched }
                val left = going?.let { leftText(it) }
                val blurred = blur && !watched && going == null
                val look = TileLook(watched, going?.let { ((it.resume ?: 0.0) / it.duration).toFloat() }, next?.optString("id") == e.optString("id") && !watched, blurred,
                    e.optInt("number"), if (showsEpisodeTitle(blur, watched)) e.optString("title") else "", peer[e.optString("id")]?.let(io.github.pedrubik2000.kumapie.lang.SharePick::badge))
                val caption = factLine(tr("Ep %d", e.optInt("number")), if (watched) tr("Watched") else left ?: length)
                val ready = e.optBoolean("ready")
                EpisodeTile(e.optString("thumb"), tr("Episode %1\$d", e.optInt("number")), caption, look, dim,
                    focusEpisode(focus, i == at).hint(if (ready) HintKind.EPISODE_FILES else HintKind.EPISODE).onPreviewKeyEvent { k ->
                        (ready && k.key == Key.DirectionDown).also { if (it && k.type == KeyEventType.KeyDown) page.others(e) }
                    }, { onMark(e) }) { onPlay(e) }
            }
        }
    }
}

private fun focusEpisode(focus: TitleFocus, entry: Boolean): Modifier =
    (if (entry) Modifier.focusRequester(focus.episodes) else Modifier).focusProperties { up = focus.main }

@Composable
private fun EpisodeTile(thumb: String, name: String, caption: String, look: TileLook, dim: RowDim, modifier: Modifier, onLongClick: (() -> Unit)?, onClick: () -> Unit) {
    val lift = remember(dim) { FocusLift(dim, 1.05f, STILL_ORIGIN) }
    DisposableEffect(lift) { onDispose { lift.release() } }
    val on by lift.onState()
    Column(Modifier.width(TILE_WIDTH).then(lift.lift())) {
        Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(PosterSlab), border = CardDefaults.border(),
            colors = arcadeCardColors(), modifier = modifier.then(lift.track()).fillMaxWidth().aspectRatio(16f / 9f).semantics { text = AnnotatedString(name) }) {
            Box(Modifier.fillMaxSize().background(Arcade.slab)) {
                var failed by remember(thumb) { mutableStateOf(false) }
                if (thumb.isNotEmpty() && !failed) AsyncImage(thumb, null, contentScale = ContentScale.Crop, onError = { failed = true },
                    modifier = Modifier.fillMaxSize().then(if (look.blurred) Modifier.blur(16.dp) else Modifier).alpha(if (look.watched) 0.55f else 1f))
                look.index?.let { Text("%02d".format(it), color = if (on) Color.Black else Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopStart).clearAndSetSemantics {}.background(if (on) Arcade.accent else Color.Black).padding(horizontal = 8.dp, vertical = 3.dp)) }
                if (look.tag) Caps(tr("Next up"), Modifier.align(Alignment.TopEnd).background(Color.Black).padding(horizontal = 8.dp, vertical = 3.dp), Arcade.accent, 11.sp, mono = true)
                if (look.watched) Text("✓", color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics {}.background(Color.Black).padding(horizontal = 8.dp, vertical = 3.dp))
                look.fraction?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
                look.badge?.let { Caps(it, Modifier.align(Alignment.BottomEnd).background(Color.Black).padding(horizontal = 8.dp, vertical = 3.dp), Colors.text, 11.sp, mono = true) }
            }
        }
        Text(caption, color = if (on) Color.Black else Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp).background(if (on) Arcade.accent else Color.Transparent).padding(horizontal = 6.dp, vertical = 2.dp))
        if (look.sub.isNotEmpty()) Text(look.sub, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun rememberPeerPlay(title: io.github.pedrubik2000.kumapie.data.Found, page: TitlePage): Pair<Map<String, io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta>, (JSONObject?) -> Unit> {
    val context = androidx.compose.ui.platform.LocalContext.current
    var peer by remember(title.id) { mutableStateOf(emptyMap<String, io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta>()) }
    LaunchedEffect(title.id) { peer = io.github.pedrubik2000.kumapie.lang.SharePeer.listed(context) }
    return peer to { e ->
        val shared = e?.takeIf { it.optString("id") in peer }?.let { io.github.pedrubik2000.kumapie.lang.SharePeer.source(context).run { onPeer(query(title, it.getString("id"), "${title.name} ${it.optInt("number")}")) } }
        (shared ?: page.play(e))?.let { context.startActivity(io.github.pedrubik2000.kumapie.StreamActivity.intent(context, it)) }
    }
}
