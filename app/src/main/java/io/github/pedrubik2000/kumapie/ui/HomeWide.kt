package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.mutableStateMapOf
import io.github.pedrubik2000.kumapie.data.Settings
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.tv.material3.Text
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import kotlinx.coroutines.delay
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos

internal val POSTER_W = 150.dp
internal val WIDE_W = 400.dp
internal val SLOT_PIN = WIDE_W - POSTER_W
private val CARD_H = 225.dp
private val INFO_H = 80.dp
private val LOGO_H = 52.dp
private val LOGO_BOX_W = 176.dp
internal const val PENDING = "pending"

@Stable
internal class Slot {
    var card by mutableStateOf<SlotCard?>(null)
    var focused by mutableStateOf(false)
    fun shown(keep: () -> Boolean): SlotCard? = card?.takeIf { focused || keep() }

    fun take() {
        if (current !== this) current?.focused = false
        current = this
        focused = true
    }

    companion object {
        private var current: Slot? = null
        fun leave() { current?.focused = false; current = null }
    }
}

internal class SlotCard(val key: String, val banner: String, val title: String, val logo: String?, val progress: Float?, val info: @Composable () -> Unit)

internal val LocalSlot = staticCompositionLocalOf<Slot?> { null }

@Composable
internal fun SlotRow(slot: Slot, keep: () -> Boolean, row: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf<Job?>(null) }
    Box(Modifier.onFocusChanged {
        leaving?.cancel()
        if (it.hasFocus) slot.take()
        else leaving = scope.launch { repeat(LEAVE_FRAMES) { withFrameNanos { } }; slot.focused = false }
    }) {
        CompositionLocalProvider(LocalSlot provides slot, content = row)
        slot.card?.let { SlotView(it, Modifier.graphicsLayer { alpha = if (slot.shown(keep) != null) 1f else 0f }) }
    }
}

private const val LEAVE_FRAMES = 2
internal const val SWAP_CAP_MS = 300L
internal const val FACES_KEPT = 4
internal const val FADE_MS = 125

@Composable
private fun SlotView(c: SlotCard, modifier: Modifier) = Column(modifier.padding(start = RAIL, top = 12.dp).width(WIDE_W)) {
    val context = LocalContext.current
    val fade = remember { Settings(context).homeFade }
    val pics = remember { mutableStateMapOf<String, Painter>() }
    var shown by remember { mutableStateOf("") }
    var shownFor by remember { mutableStateOf(c) }
    var loaded by remember { mutableStateOf("") }
    var onScreen by remember { mutableStateOf(c) }
    val cards = remember { mutableStateMapOf<String, SlotCard>() }
    val order = remember { ArrayDeque<String>() }
    fun swap(to: SlotCard, picture: Painter?) {
        cards[onScreen.key] = onScreen
        cards[to.key] = to
        if (picture != null) pics[to.key] = picture else pics.remove(to.key)
        order.remove(to.key)
        order.addLast(to.key)
        while (order.size > FACES_KEPT) order.removeFirst().let { cards.remove(it); pics.remove(it) }
        onScreen = to
    }
    val px = with(LocalDensity.current) { WIDE_W.roundToPx() to CARD_H.roundToPx() }
    val asked = PicturePreview.of(c.key) ?: c.banner
    if (asked != PENDING && (asked != shown || shownFor.key != c.key)) {
        shown = asked
        shownFor = c
        if (loaded == asked) swap(c, pics[onScreen.key])
    } else if (shownFor.key == c.key && shownFor !== c) shownFor = c
    if (onScreen.key == c.key && onScreen !== c) onScreen = c
    LaunchedEffect(c.key) {
        delay(SWAP_CAP_MS)
        if (onScreen.key != c.key) swap(c, null)
    }
    fun cardOf(k: String) = if (k == onScreen.key) onScreen else cards[k]
    val face: @Composable (String) -> Unit = { k ->
        cardOf(k)?.let { s ->
            Box(Modifier.fillMaxSize()) {
                pics[k]?.let { Image(it, s.title, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop) }
                Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp).width(LOGO_BOX_W)) { LogoTitle(s.logo) { CardName(s.title) } }
                s.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
            }
        }
    }
    val info: @Composable (String) -> Unit = { k -> cardOf(k)?.let { s -> key(k) { s.info() } } }
    Box(Modifier.size(WIDE_W, CARD_H).clip(PosterSlab).border(3.dp, Colors.accent, PosterSlab)) {
        AsyncImage(ImageRequest.Builder(context).data(shown).size(px.first, px.second).scale(Scale.FILL).precision(Precision.INEXACT).build(), null,
            Modifier.fillMaxSize().alpha(if (pics[onScreen.key] == null && shownFor.key == onScreen.key) 1f else 0f), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop,
            onSuccess = { if (onScreen.key != c.key || shownFor.key == c.key) { loaded = shown; swap(shownFor, it.painter) } },
            onError = { if (onScreen.key != c.key || shownFor.key == c.key) swap(shownFor, null) })
        if (fade) Crossfade(onScreen.key, Modifier.fillMaxSize(), tween(FADE_MS, easing = LinearEasing), "box", face) else face(onScreen.key)
    }
    Box(Modifier.fillMaxWidth().height(INFO_H).padding(top = 12.dp)) {
        if (fade) Crossfade(onScreen.key, Modifier.fillMaxSize(), tween(FADE_MS, easing = LinearEasing), "info", info) else info(onScreen.key)
    }
}

@Composable
internal fun HomeCard(poster: String, pictureKey: String, banner: @Composable (Boolean) -> String, title: String, progress: Float?, hint: HintKind, modifier: Modifier,
                      info: @Composable () -> Unit, logo: @Composable () -> String? = { "" }, onLongClick: (() -> Unit)? = null, line: String? = null, onClick: () -> Unit) {
    val slot = LocalSlot.current
    var focused by remember { mutableStateOf(false) }
    if (slot != null && (focused || slot.card == null)) {
        val card = SlotCard(pictureKey, banner(true), title, logo(), progress, info)
        SideEffect { if (focused || slot.card == null) slot.card = card }
    }
    Column(Modifier.width(POSTER_W)) {
        Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(PosterSlab), border = NO_BORDER, colors = arcadeCardColors(),
            modifier = modifier.hint(hint).onFocusChanged { focused = it.isFocused }.fillMaxWidth().height(CARD_H)) {
            Box(Modifier.fillMaxSize()) {
                Cover(poster, title.replace('.', ' ').replace('_', ' '), Modifier.fillMaxSize(), fontSize = 13.sp, description = title)
                if (!focused) progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
            }
        }
        if (line == null) Spacer(Modifier.height(INFO_H))
        else Text(line, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, maxLines = 1,
            modifier = Modifier.height(INFO_H).padding(top = 8.dp))
    }
}

private val NO_BORDER @Composable get() = androidx.tv.material3.CardDefaults.border(border = androidx.tv.material3.Border.None, focusedBorder = androidx.tv.material3.Border.None)

@Composable
internal fun cardBanner(key: String, fallback: String, type: String, api: Discovery, ask: Boolean): String {
    val context = LocalContext.current
    var big by remember(key, PicturePreview.version) {
        mutableStateOf(Backdrops.chosen(context, key) ?: Logos.backdrop(context, key) ?: if (ask && !Logos.backdropSettled(context, key)) PENDING else Backdrops.saved(context, key) ?: fallback)
    }
    if (ask) LaunchedEffect(key, PicturePreview.version) {
        if (Backdrops.chosen(context, key) != null || Logos.backdrop(context, key) != null) return@LaunchedEffect
        delay(PICTURE_DEBOUNCE_MS)
        Logos.lookup(context, key) { api.discoverMeta(type, key) }
        big = Logos.backdrop(context, key) ?: Backdrops.get(context, api, type, key) ?: fallback
    }
    return PicturePreview.of(key) ?: big
}

@Composable
internal fun TargetInfo(t: HeroTarget, levels: Levels?) {
    val d = levels?.of(t.kitsu())
    when (t) {
        is ContinueTarget -> InfoText(t.infoLine(System.currentTimeMillis() / 1000), d)
        is ListTarget -> InfoText(t.facts(), d)
        else -> Unit
    }
}

@Composable
private fun CardName(title: String) =
    Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(WIDE_W - 28.dp).height(LOGO_H), contentAlignment = Alignment.BottomStart) {
        Text(title, color = Colors.text, fontFamily = lookFace(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)))
    }
