package io.github.pedrubik2000.kumapie.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import io.github.pedrubik2000.kumapie.data.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr

internal val TOP_CARD_TOP = 56.dp
internal val TOP_CARD_H = 380.dp
internal val TOP_LOGO_W = 420.dp

@Composable
internal fun HomeHero(focus: HomeFocus, warm: Pair<String, String>, fresh: Set<String>, api: Discovery, first: FocusRequester, below: FocusRequester,
                      emptyHome: Boolean, hasBelow: Boolean, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit, onDiscovered: (Found) -> Unit = {}) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        GlyphWarm(warm.first, warm.second, Modifier.matchParentSize())
        val fade = remember { Settings(context).homeFade }
        var picKey by remember { mutableStateOf<String?>(null) }
        if (focus.tall) focus.lastTop = focus.target
        val pictured = focus.lastTop
        Box(Modifier.graphicsLayer { alpha = if (focus.tall) 1f else 0f }) {
            HeroPicture(pictured, api, (pictured as? ResumeTarget)?.show?.id in fresh, fade) { picKey = it }
        }
        if (focus.tall) {
            val key = focus.target?.key
            val shownAlpha = remember { Animatable(1f) }
            var faded by remember { mutableStateOf(key.takeIf { it == picKey }) }
            LaunchedEffect(key) {
                if (faded == key) { shownAlpha.snapTo(1f); return@LaunchedEffect }
                withTimeoutOrNull(SWAP_CAP_MS) { snapshotFlow { picKey }.first { it == key } }
                if (!fade) { faded = key; shownAlpha.snapTo(1f); return@LaunchedEffect }
                shownAlpha.snapTo(0f)
                faded = key
                shownAlpha.animateTo(1f, tween(FADE_MS, easing = LinearEasing))
            }
            Box(Modifier.onFocusChanged { focus.topHasFocus = it.hasFocus; if (it.hasFocus) Slot.leave() }.graphicsLayer { alpha = if (faded != key) 0f else shownAlpha.value }) {
                HeroTop(focus, first, below, api, emptyHome, hasBelow, onPlay, onShow, onDiscover, onDiscovered)
            }
        }
    }
}

private val TopCard = Modifier.padding(start = RAIL, top = TOP_CARD_TOP, end = 24.dp).fillMaxWidth().height(TOP_CARD_H)
internal val TopInside = Modifier.padding(start = 28.dp, bottom = 24.dp, end = 24.dp)

@Composable
private fun HeroPicture(shown: HeroTarget?, api: Discovery, new: Boolean, fade: Boolean, onShown: (String?) -> Unit) {
    val asked = shown?.let { cardBanner(it.key, it.fallback(), it.type(), api, it.kitsu() != null) }.orEmpty()
    var picture by remember { mutableStateOf("") }
    if (asked != PENDING) picture = asked.replace("/t/p/w780/", "/t/p/w1280/")
    val context = LocalContext.current
    LaunchedEffect(picture) { if (shown is ResumeTarget && picture.isNotEmpty()) Backdrops.putHero(context, picture) }
    Box(TopCard.clip(PosterSlab)) {
        FadePicture(picture, shown?.key, fade, Modifier.fillMaxSize(), onShown)
        if (new) Text(tr("New episode").uppercase(), color = Color.Black, style = Arcade.caps, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp).background(Arcade.accent).padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun HeroTop(focus: HomeFocus, first: FocusRequester, below: FocusRequester, api: Discovery, emptyHome: Boolean, hasBelow: Boolean,
                    onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit, onDiscovered: (Found) -> Unit) {
    val logo = heroLogo(focus.target, api)
    when (val t = focus.target) {
        is ResumeTarget -> Box(TopCard, contentAlignment = Alignment.BottomStart) { ResumeText(t, focus, first, below, onPlay, onShow, logo) }
        is ListTarget -> Box(TopCard, contentAlignment = Alignment.BottomStart) { Column(TopInside.width(600.dp)) {
            Box(Modifier.width(TOP_LOGO_W)) { HeroTitle(t.title(), 60, logo, 2f) }
            Box(Modifier.padding(top = 8.dp).background(OnPicture).padding(horizontal = 10.dp).padding(bottom = 6.dp)) { MetaLine(tr("From your Planning list") + " · " + t.facts()) }
            Button(onClick = { onDiscovered(t.mine.found()) }, colors = onPictureButton(), scale = FLAT, modifier = Modifier.padding(top = 16.dp).hint(HintKind.HERO).focusRequester(first).then(focus.settled()).focusProperties { down = focus.down(0, below) }) {
                Text(tr("Open").uppercase(), style = Arcade.caps)
            }
        } }
        null -> Column(Modifier.padding(start = RAIL, top = 72.dp, end = 32.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HeroLabel("AniList")
            Text(tr("Find something to watch in Discover: what you play shows up here."), color = Colors.text, fontSize = 20.sp)
            Button(onClick = onDiscover, modifier = (if (emptyHome) Modifier.focusRequester(first) else Modifier).then(focus.forget()).then(focus.settled())
                .focusProperties { if (emptyHome) down = if (hasBelow) below else FocusRequester.Cancel }) { Text(tr("Find something to watch").uppercase(), style = Arcade.caps) }
        }
        else -> Unit
    }
}

@Composable
private fun FadePicture(url: String, key: String?, fade: Boolean, modifier: Modifier, onShown: (String?) -> Unit) = Box(modifier) {
    val pics = remember { mutableStateMapOf<String, Painter>() }
    val owners = remember { HashMap<String, String?>() }
    owners[url] = key
    var shown by remember { mutableStateOf(url) }
    val order = remember { ArrayDeque<String>() }
    fun keep(u: String) {
        order.remove(u)
        order.addLast(u)
        while (order.size > FACES_KEPT) pics.remove(order.removeFirst())
    }
    AsyncImage(url, null, Modifier.fillMaxSize().alpha(if (pics[shown] == null) 1f else 0f), contentScale = ContentScale.Crop,
        onSuccess = { keep(url); pics[url] = it.painter; shown = url; onShown(owners[url]) },
        onError = { keep(url); pics.remove(url); shown = url; onShown(owners[url]) })
    val draw: @Composable (String) -> Unit = { u -> pics[u]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
    if (fade) Crossfade(shown, Modifier.fillMaxSize(), tween(FADE_MS, easing = LinearEasing), "billboard", draw) else draw(shown)
}
