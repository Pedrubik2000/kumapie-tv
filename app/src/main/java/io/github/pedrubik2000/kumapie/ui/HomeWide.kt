package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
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
import coil3.request.crossfade
import androidx.tv.material3.Text
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import kotlinx.coroutines.delay
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos

internal const val GROW_MS = 180
internal val POSTER_W = 120.dp
internal val WIDE_W = 320.dp
internal val SLOT_PIN = WIDE_W - POSTER_W
private val CARD_H = 180.dp
private val INFO_H = 112.dp
private val LOGO_H = 42.dp
private val LOGO_BOX_W = 140.dp
private const val FADE_MS = 150
internal const val PENDING = "pending"

@Stable
internal class Slot {
    var card by mutableStateOf<SlotCard?>(null)
    var focused by mutableStateOf(false)
    fun shown(keep: () -> Boolean): SlotCard? = card?.takeIf { focused || keep() }
}

internal class SlotCard(val key: String, val banner: String, val title: String, val logo: String?, val progress: Float?, val info: @Composable () -> Unit)

internal val LocalSlot = staticCompositionLocalOf<Slot?> { null }

@Composable
internal fun SlotRow(slot: Slot, keep: () -> Boolean, row: @Composable () -> Unit) = Box(Modifier.onFocusChanged { slot.focused = it.hasFocus; if (!it.hasFocus && !keep()) slot.card = null }) {
    CompositionLocalProvider(LocalSlot provides slot, content = row)
    slot.shown(keep)?.let { SlotView(it) }
}

@Composable
private fun SlotView(c: SlotCard) = Column(Modifier.padding(start = RAIL, top = 12.dp).width(WIDE_W)) {
    Box(Modifier.size(WIDE_W, CARD_H).clip(PosterSlab).background(Color.Black).border(3.dp, Colors.accent, PosterSlab)) {
        var last by remember { mutableStateOf<Painter?>(null) }
        var shown by remember { mutableStateOf("") }
        val asked = PicturePreview.of(c.key) ?: c.banner
        if (asked != PENDING) shown = asked
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(shown).crossfade(FADE_MS).build(), c.title, Modifier.fillMaxSize(),
            placeholder = last, alignment = Alignment.TopCenter, contentScale = ContentScale.Crop, onSuccess = { last = it.painter })
        Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp).width(LOGO_BOX_W)) { LogoTitle(c.logo) { CardName(c.title) } }
        c.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
    }
    Box(Modifier.fillMaxWidth().height(INFO_H).padding(top = 12.dp)) { key(c.key) { c.info() } }
}

@Composable
internal fun HomeCard(poster: String, pictureKey: String, banner: @Composable (Boolean) -> String, title: String, progress: Float?, hint: HintKind, modifier: Modifier,
                      info: @Composable () -> Unit, logo: @Composable () -> String? = { "" }, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val slot = LocalSlot.current
    var focused by remember { mutableStateOf(false) }
    if (slot != null && focused) {
        val card = SlotCard(pictureKey, banner(true), title, logo(), progress, info)
        SideEffect { slot.card = card }
    }
    Column(Modifier.width(POSTER_W)) {
        Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(PosterSlab), border = NO_BORDER, colors = arcadeCardColors(),
            modifier = modifier.hint(hint).onFocusChanged { focused = it.isFocused }.fillMaxWidth().height(CARD_H)) {
            Box(Modifier.fillMaxSize()) {
                Cover(poster, title.replace('.', ' ').replace('_', ' '), Modifier.fillMaxSize(), fontSize = 13.sp, description = title)
                if (!focused) progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
            }
        }
        Spacer(Modifier.height(INFO_H))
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
