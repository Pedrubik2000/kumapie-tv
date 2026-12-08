package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class Spot(val at: Int, val index: Int, val key: Any, val first: Int = index, val offset: Int = 0)

@Stable
class HomeMemory {
    var last: Spot? = null
}

@Stable
class HomeFocus(first: HeroTarget?, val memory: HomeMemory = HomeMemory()) {
    private val cards = HashMap<String, FocusRequester>()
    val rows = HashMap<Int, LazyListState>()
    var target by mutableStateOf(first)
    var row by mutableIntStateOf(0)
    val tall: Boolean get() = target.let { it == null || it is ResumeTarget }
    var back: FocusRequester? = null
    private val starts = HashMap<Any, FocusRequester>()

    fun start(key: Any): Modifier {
        val r = starts.getOrPut(key) { FocusRequester() }
        return Modifier.focusRequester(r).onFocusChanged { if (it.isFocused) back = r }
    }

    fun card(at: Int, key: Any): Modifier {
        val id = "$at:$key"
        return Modifier.focusRequester(cards.getOrPut(id) { FocusRequester() })
            .onFocusChanged { if (it.isFocused && memory.last?.let { m -> "${m.at}:${m.key}" } != id) memory.last = null }
    }

    fun spot(at: Int, index: Int, key: Any): Spot = rows[at].let { Spot(at, index, key, it?.firstVisibleItemIndex ?: index, it?.firstVisibleItemScrollOffset ?: 0) }

    fun leaving(at: Int, index: Int, key: Any) { memory.last = spot(at, index, key) }

    private suspend fun show(s: Spot, frame: Int) {
        runCatching { if (frame < RESTORE_FRAMES / 2) rows[s.at]?.scrollToItem(s.first, s.offset) else rows[s.at]?.scrollToItem(s.index) }
    }

    fun refocus(at: Int, key: Any): Boolean = cards["$at:$key"]?.let { runCatching { it.requestFocus() }.getOrDefault(false) } == true

    suspend fun bring(at: Int, index: Int, key: Any) {
        val s = spot(at, index, key)
        repeat(RESTORE_FRAMES) {
            show(s, it)
            withFrameNanos { }
            if (refocus(at, key)) return
        }
    }

    suspend fun restore(list: LazyListState): Boolean {
        val s = memory.last ?: return false
        repeat(RESTORE_FRAMES) {
            if (memory.last !== s) return true
            runCatching { list.scrollToItem(s.at) }
            show(s, it)
            withFrameNanos { }
            if (refocus(s.at, s.key)) {
                if (memory.last === s) memory.last = null
                return true
            }
        }
        if (memory.last === s) memory.last = null
        runCatching { list.scrollToItem(0) }
        runCatching { rows[s.at]?.scrollToItem(0) }
        return false
    }

    fun settled(): Modifier = Modifier.onFocusChanged { if (it.isFocused) memory.last = null }

    fun forget(): Modifier = Modifier.onFocusChanged { if (it.isFocused) back = null }

    var toTop: (() -> Unit)? = null

    fun returnFromRail(): Boolean {
        val had = back != null
        if (back?.requestFocus(FocusDirection.Enter) == true) return true
        back = null
        if (!had) return false
        toTop?.invoke()
        return true
    }
}

private const val RESTORE_FRAMES = 30
internal const val LOGIN_START = "login"

private val HERO_HEIGHT = 390.dp
private const val PICTURE_DEBOUNCE_MS = 500L
private const val LOGO_WAIT_MS = 3000L
private const val SHADE_SCALE = 4f
internal fun eased(vararg alphas: Pair<Float, Float>) = alphas.map { (at, a) -> at to Arcade.background.copy(alpha = a) }.toTypedArray()
private val FADE_TALL = Brush.verticalGradient(*eased(0.4f to 0f, 0.55f to 0.12f, 0.7f to 0.42f, 0.85f to 0.82f, 1f to 1f))
internal val HOME_FADE_SHORT = Brush.verticalGradient(*eased(0.3f to 0f, 0.45f to 0.12f, 0.6f to 0.42f, 0.75f to 0.82f, 0.9f to 1f))
internal val HOME_LEFT = Brush.horizontalGradient(*eased(0f to 1f, 0.2f to 0.94f, 0.4f to 0.78f, 0.6f to 0.48f, 0.8f to 0.2f, 1f to 0.08f))
internal val HOME_BOTTOM = Brush.verticalGradient(*eased(0.35f to 0f, 0.55f to 0.2f, 0.75f to 0.62f, 0.92f to 0.96f, 1f to 1f))
internal val HOME_TOP = Brush.verticalGradient(*eased(0f to 0.9f, 0.08f to 0.82f, 0.16f to 0.6f, 0.25f to 0.28f, 0.35f to 0f))
internal val SCRIM_LEFT = Brush.horizontalGradient(0f to Arcade.background, 0.24f to Arcade.background.copy(alpha = 0.93f), 0.5f to Arcade.background.copy(alpha = 0.66f),
    0.8f to Arcade.background.copy(alpha = 0.22f), 1f to Arcade.background.copy(alpha = 0.1f))
internal val SCRIM_BOTTOM = Brush.verticalGradient(0.45f to Color.Transparent, 0.75f to Arcade.background.copy(alpha = 0.6f), 1f to Arcade.background)
internal val SCRIM_TOP = Brush.verticalGradient(0f to Arcade.background.copy(alpha = 0.85f), 0.22f to Color.Transparent)

@Composable
internal fun HomeHero(focus: HomeFocus, warm: Pair<String, String>, api: Discovery, levels: Levels?, first: FocusRequester, below: FocusRequester,
                      emptyHome: Boolean, hasBelow: Boolean, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit) {
    val picture = heroPicture(focus.target, api)
    val logo = heroLogo(focus.target, api)
    Box(Modifier.fillMaxWidth().height(HERO_HEIGHT)) {
        GlyphWarm(warm.first, warm.second, Modifier.matchParentSize())
        HeroBackdrop(picture, { if (focus.tall) FADE_TALL else HOME_FADE_SHORT }, Modifier.matchParentSize(), HOME_LEFT, HOME_BOTTOM, HOME_TOP)
        when (val t = focus.target) {
            is ResumeTarget -> ResumeText(t, focus, first, below, onPlay, onShow, logo)
            is ContinueTarget -> {
                val now = System.currentTimeMillis() / 1000
                InfoText(t, t.facts(), listOfNotNull(t.airsAt(now)?.let { soonPill(t.episode, it, now) }), levels, logo)
            }
            is ListTarget -> InfoText(t, t.facts(), t.chips(), levels, logo)
            is FoundTarget -> Unit
            null -> Column(Modifier.padding(start = RAIL, top = 72.dp, end = 32.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HeroLabel("AniList")
                Text(tr("Find something to watch in Discover: what you play shows up here."), color = Colors.text, fontSize = 20.sp)
                Button(onClick = onDiscover, modifier = (if (emptyHome) Modifier.focusRequester(first) else Modifier).then(focus.forget()).then(focus.settled())
                    .focusProperties { if (emptyHome) down = if (hasBelow) below else FocusRequester.Cancel }) { Text(tr("Find something to watch").uppercase(), style = Arcade.caps) }
            }
        }
    }
}

@Composable
internal fun HeroBackdrop(picture: String, fade: () -> Brush, modifier: Modifier, left: Brush = SCRIM_LEFT, bottom: Brush = SCRIM_BOTTOM, top: Brush = SCRIM_TOP) {
    DisposableEffect(Unit) { glowCovered.value = true; onDispose { glowCovered.value = false } }
    val shaded = remember(left, bottom, top) { Modifier.shade(fade, left, bottom, top) }
    Box(modifier.then(shaded)) {
        Cover(picture, "", Modifier.matchParentSize(), showTitle = false, alignment = Alignment.TopCenter, description = null, hero = true)
    }
}

private fun Modifier.shade(fade: () -> Brush, left: Brush, bottom: Brush, top: Brush): Modifier = drawWithCache {
    val w = (size.width / SHADE_SCALE).toInt().coerceAtLeast(1)
    val h = (size.height / SHADE_SCALE).toInt().coerceAtLeast(1)
    val shade = ImageBitmap(w, h)
    val f = fade()
    CanvasDrawScope().draw(this, layoutDirection, Canvas(shade), Size(w.toFloat(), h.toFloat())) {
        drawRect(left)
        drawRect(bottom)
        drawRect(top)
        drawRect(f)
    }
    onDrawWithContent {
        drawContent()
        drawImage(shade, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
    }
}

@Composable
internal fun heroPicture(target: HeroTarget?, api: Discovery): String {
    val context = LocalContext.current
    var picture by remember { mutableStateOf(target?.let { Backdrops.saved(context, it.key) ?: it.fallback() }.orEmpty()) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(target?.key, PicturePreview.version) {
        val t = target ?: return@LaunchedEffect
        if (settled) delay(PICTURE_DEBOUNCE_MS)
        settled = true
        picture = Backdrops.saved(context, t.key) ?: t.fallback()
        if (t.kitsu() != null) Backdrops.get(context, api, t.type(), t.key)?.let { picture = it }
        if (t is ResumeTarget) Backdrops.putHero(context, picture)
    }
    return PicturePreview.of(target?.key) ?: picture
}

@Composable
internal fun HeroLabel(text: String) =
    Text(text.uppercase(), color = Arcade.accent, fontFamily = LookFonts.caps, fontSize = 14.sp, letterSpacing = 0.14.em)

private fun heroStyle(text: String, px: Int) = TextStyle(fontFamily = lookFace(text), fontWeight = FontWeight.Bold, fontSize = px.sp, lineHeight = (px * 9 / 8).sp)

@Composable
private fun HeroTitle(text: String, size: Int, logo: String?) = LogoTitle(logo) { HeroText(text, size) }

@Composable
internal fun heroLogo(target: HeroTarget?, api: Discovery): String? {
    val context = LocalContext.current
    val key = target?.takeIf { it.kitsu() != null }?.key
    var logo by remember(key) { mutableStateOf(if (key == null) "" else Logos.saved(context, key)) }
    LaunchedEffect(key) {
        val t = target ?: return@LaunchedEffect
        key ?: return@LaunchedEffect
        if (logo != null) return@LaunchedEffect
        delay(PICTURE_DEBOUNCE_MS)
        logo = withTimeoutOrNull(LOGO_WAIT_MS) { Logos.get(context, key) { api.discoverMeta(t.type(), key).optString("logo") } }.orEmpty()
    }
    return logo
}

@Composable
private fun HeroText(text: String, size: Int) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val width = constraints.maxWidth
        val px = remember(text, width, size) {
            val floor = size * 60 / 100
            (size downTo floor step 2).firstOrNull { s ->
                !measurer.measure(text, heroStyle(text, s), overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = width)).hasVisualOverflow
            } ?: floor
        }
        Text(text, color = Colors.text, style = heroStyle(text, px), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MetaLine(text: String) =
    Text(text, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun ResumeText(t: ResumeTarget, focus: HomeFocus, first: FocusRequester, below: FocusRequester, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, logo: String?) {
    val e = t.episode
    val now = System.currentTimeMillis() / 1000
    val soon = t.airsAt(now)
    val rf = LocalReviewFirst.current.takeIf { soon == null }
    Column(Modifier.padding(start = RAIL, top = 72.dp, end = 24.dp).width(if (rf != null) 760.dp else 600.dp)) {
        HeroLabel(t.eyebrow())
        HeroTitle(t.title(), 52, logo)
        val lead = factLine(e.title, soon?.let { ContinueHidden.airsText(it, now) } ?: resumeLine(e), if (rf != null) null else episodesText(t.mine?.episodes ?: t.show.episodes.size))
        if (rf != null) Text(buildAnnotatedString { withStyle(SpanStyle(color = Arcade.accent)) { append(dueText(rf.due)) }; append(" · " + lead) },
            color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        else MetaLine(lead)
        if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.width(380.dp).padding(top = 12.dp))
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val main = Modifier.hint(HintKind.HERO).focusRequester(first).then(focus.settled()).focusProperties { down = below }
            if (soon == null) {
                Button(onClick = { if (rf != null) rf.start(t.show, e) else onPlay(t.show, e) }, modifier = main) {
                    Text(if (rf != null) tr("Review %1\$d, then play", rf.due).uppercase() + "  ▶" else "▶  " + tr("Resume").uppercase(), style = Arcade.caps)
                }
                if (rf != null) Button(onClick = { onPlay(t.show, e) }, modifier = Modifier.hint(HintKind.HERO).focusProperties { down = below }) { Text(tr("Play now").uppercase(), style = Arcade.caps) }
            } else Text(soonPill(e, soon, now), color = Colors.dim, maxLines = 1, modifier = Modifier.background(block(10)).padding(horizontal = 20.dp, vertical = 12.dp))
            Button(onClick = { TitleEntry.episodes = true; onShow(t.show) }, modifier = (if (soon == null) Modifier else Modifier.focusRequester(first).then(focus.settled())).hint(HintKind.HERO).focusProperties { down = below }) { Text(tr("Episodes").uppercase(), style = Arcade.caps) }
        }
    }
}

@Composable
internal fun InfoText(t: HeroTarget, facts: String, chips: List<String>, levels: Levels?, logo: String? = "") {
    Column(Modifier.padding(start = RAIL, top = 56.dp, end = 24.dp).width(900.dp)) {
        HeroLabel(t.eyebrow())
        HeroTitle(t.title(), 44, logo)
        MetaLine(facts)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t is ContinueTarget) episodeStrip(t.episode.number, leftText(t.episode), t.mine?.episodes ?: t.show.episodes.size.takeIf { it > 1 })
                .forEach { Chip(it.text, it.current) }
            chips.forEach { Chip(it, false) }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            levels?.of(t.kitsu())?.let { DifficultyLine(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                KeyCap("OK")
                Text(tr("Open the title page"), color = Colors.dim, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun Chip(text: String, current: Boolean) =
    Text(text, color = if (current) Arcade.accent else Colors.text, fontSize = 14.sp, fontFamily = LookFonts.mono, maxLines = 1,
        modifier = Modifier.background(block(10)).padding(horizontal = 12.dp, vertical = 6.dp))

@Composable
internal fun DifficultyLine(d: io.github.pedrubik2000.kumapie.lang.TitleDifficulty) =
    Text(buildAnnotatedString {
        append(tr("Difficulty") + " ")
        withStyle(SpanStyle(color = difficultyColour(d), fontWeight = FontWeight.Bold)) { append("${d.percent}%") }
        append(" · " + d.label)
    }, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
