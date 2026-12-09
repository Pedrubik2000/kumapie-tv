package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
class HomeFocus(first: HeroTarget?, val memory: HomeMemory = HomeMemory(), folded0: Boolean = false, val classic: Boolean = false) {
    private val cards = HashMap<String, FocusRequester>()
    val rows = HashMap<Int, LazyListState>()
    var target by mutableStateOf(first)
    var row by mutableIntStateOf(0)
    var folded by mutableStateOf(folded0)
    var rotate by mutableStateOf(true)
    var lastTop: HeroTarget? = null
    var topHasFocus = false
    var col = 0
    var removed: String? = null
    var rowAt = 0
    val rowKeys = HashMap<Int, List<Any>>()
    var scope: kotlinx.coroutines.CoroutineScope? = null

    suspend fun wrap(at: Int, to: Int) {
        val key = rowKeys[at]?.getOrNull(to) ?: return
        repeat(RESTORE_FRAMES) {
            runCatching { rows[at]?.scrollToItem(to) }
            withFrameNanos { }
            if (refocus(at, key)) return
        }
    }

    val tall: Boolean get() = if (classic) target.let { it == null || it is ResumeTarget } else !folded
    var back: FocusRequester? = null
    private val starts = HashMap<Any, FocusRequester>()

    fun start(key: Any): Modifier {
        val r = starts.getOrPut(key) { FocusRequester() }
        return Modifier.focusRequester(r).onFocusChanged { if (it.isFocused) back = r }
    }

    fun card(at: Int, key: Any): Modifier {
        val id = "$at:$key"
        return Modifier.focusRequester(cards.getOrPut(id) { FocusRequester() })
            .onFocusChanged { if (it.isFocused && id != removed && memory.last?.let { m -> "${m.at}:${m.key}" } != id) memory.last = null }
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

    fun settled(): Modifier = Modifier.onFocusChanged { if (it.isFocused) { memory.last = null; folded = false } }

    fun reached(at: Int, index: Int) {
        folded = true
        rowAt = at
        col = index
        lastCol[at] = index to rows[at]
    }

    private val lastCol = HashMap<Int, Pair<Int, LazyListState?>>()

    fun down(at: Int, fallback: FocusRequester): FocusRequester {
        val (i, state) = lastCol[at] ?: return fallback
        if (state !== rows[at]) return fallback
        if (rows[at]?.layoutInfo?.visibleItemsInfo?.any { it.index == i } != true) return fallback
        return cards["$at:${rowKeys[at]?.getOrNull(i) ?: "loop$i"}"] ?: fallback
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun straight(at: Int): Modifier = Modifier.focusProperties {
        enter = { d ->
            val info = rows[at]?.layoutInfo
            val keys = rowKeys[at]
            val x = rows[rowAt]?.layoutInfo?.visibleItemsInfo?.firstOrNull { it.index == col }?.offset
            val near = if (x != null && (d == FocusDirection.Up || d == FocusDirection.Down)) info?.visibleItemsInfo?.minByOrNull { kotlin.math.abs(it.offset - x) } else null
            near?.let { cards["$at:${keys?.getOrNull(it.index) ?: "loop${it.index}"}"] } ?: FocusRequester.Default
        }
    }.focusGroup()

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

internal val HERO_HEIGHT = 390.dp
internal const val PICTURE_DEBOUNCE_MS = 500L
private const val LOGO_WAIT_MS = 3000L
private const val SHADE_SCALE = 4f
internal fun eased(vararg alphas: Pair<Float, Float>) = alphas.map { (at, a) -> at to Arcade.background.copy(alpha = a) }.toTypedArray()
internal val FADE_TALL = Brush.verticalGradient(*eased(0.4f to 0f, 0.55f to 0.12f, 0.7f to 0.42f, 0.85f to 0.82f, 1f to 1f))
internal val HOME_FADE_SHORT = Brush.verticalGradient(*eased(0.3f to 0f, 0.45f to 0.12f, 0.6f to 0.42f, 0.75f to 0.82f, 0.9f to 1f))
internal val HOME_LEFT = Brush.horizontalGradient(*eased(0f to 1f, 0.2f to 0.94f, 0.4f to 0.78f, 0.6f to 0.48f, 0.8f to 0.2f, 1f to 0.08f))
internal val HOME_BOTTOM = Brush.verticalGradient(*eased(0.35f to 0f, 0.55f to 0.2f, 0.75f to 0.62f, 0.92f to 0.96f, 1f to 1f))
internal val HOME_TOP = Brush.verticalGradient(*eased(0f to 0.9f, 0.08f to 0.82f, 0.16f to 0.6f, 0.25f to 0.28f, 0.35f to 0f))
internal val SCRIM_LEFT = Brush.horizontalGradient(0f to Arcade.background, 0.24f to Arcade.background.copy(alpha = 0.93f), 0.5f to Arcade.background.copy(alpha = 0.66f),
    0.8f to Arcade.background.copy(alpha = 0.22f), 1f to Arcade.background.copy(alpha = 0.1f))
internal val SCRIM_BOTTOM = Brush.verticalGradient(0.45f to Color.Transparent, 0.75f to Arcade.background.copy(alpha = 0.6f), 1f to Arcade.background)
internal val SCRIM_TOP = Brush.verticalGradient(0f to Arcade.background.copy(alpha = 0.85f), 0.22f to Color.Transparent)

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

private fun heroStyle(text: String, px: Int) = TextStyle(fontFamily = lookFace(text), fontWeight = FontWeight.Bold, fontSize = px.sp, lineHeight = (px * 9 / 8).sp,
    shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black, blurRadius = 12f))

@Composable
internal fun HeroTitle(text: String, size: Int, logo: String?, grow: Float = 1f) = LogoTitle(logo, grow) { HeroText(text, size) }

@Composable
internal fun heroLogo(target: HeroTarget?, api: Discovery): String? {
    val context = LocalContext.current
    val key = target?.takeIf { it.kitsu() != null }?.key
    var logo by remember(key) { mutableStateOf(if (key == null) "" else Logos.tmdbSaved(context, key) ?: Logos.saved(context, key)) }
    LaunchedEffect(key) {
        val t = target ?: return@LaunchedEffect
        key ?: return@LaunchedEffect
        if (logo != null && Logos.settled(context, key)) return@LaunchedEffect
        delay(PICTURE_DEBOUNCE_MS)
        logo = withTimeoutOrNull(LOGO_WAIT_MS) { Logos.lookup(context, key) { api.discoverMeta(t.type(), key) } }.orEmpty()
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
internal fun MetaLine(text: String, size: androidx.compose.ui.unit.TextUnit = 16.sp) =
    Text(text, color = Colors.text, fontFamily = LookFonts.mono, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))

internal val OnPicture = androidx.compose.ui.graphics.Color.Black

internal val FLAT = androidx.tv.material3.ButtonDefaults.scale(focusedScale = 1f)

@Composable
internal fun onPictureButton() = androidx.tv.material3.ButtonDefaults.colors(containerColor = OnPicture, contentColor = Colors.text,
    focusedContainerColor = Arcade.accent, focusedContentColor = androidx.compose.ui.graphics.Color.Black,
    pressedContainerColor = Arcade.accent, pressedContentColor = androidx.compose.ui.graphics.Color.Black)



@Composable
internal fun ResumeText(t: ResumeTarget, focus: HomeFocus, first: FocusRequester, below: FocusRequester, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, logo: String?) {
    val e = t.episode
    val now = System.currentTimeMillis() / 1000
    val soon = t.airsAt(now)
    val rf = LocalReviewFirst.current.takeIf { soon == null }
    Column(TopInside.width(if (rf != null) 760.dp else 600.dp)) {
        Box(Modifier.width(TOP_LOGO_W)) { HeroTitle(t.title(), 60, logo, 2f) }
        val lead = factLine(e.title, soon?.let { ContinueHidden.airsText(it, now) } ?: resumeLine(e), if (rf != null) null else episodesText(t.mine?.episodes ?: t.show.episodes.size))
        Column(Modifier.padding(top = 8.dp).width(IntrinsicSize.Max).background(OnPicture)) {
            if (rf != null) Text(buildAnnotatedString { withStyle(SpanStyle(color = Arcade.accent)) { append(dueText(rf.due)) }; append(" · " + lead) },
                color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            else Box(Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp)) { MetaLine(lead) }
            if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.fillMaxWidth())
        }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val main = Modifier.hint(HintKind.HERO).focusRequester(first).then(focus.settled()).focusProperties { down = focus.down(0, below) }
            if (soon == null) {
                Button(onClick = { if (rf != null) rf.start(t.show, e) else onPlay(t.show, e) }, modifier = main, colors = onPictureButton(), scale = FLAT) {
                    Text(if (rf != null) tr("Review %1\$d, then play", rf.due).uppercase() + "  ▶" else "▶  " + tr("Resume").uppercase(), style = Arcade.caps)
                }
                if (rf != null) Button(onClick = { onPlay(t.show, e) }, colors = onPictureButton(), scale = FLAT, modifier = Modifier.hint(HintKind.HERO).then(focus.settled()).focusProperties { down = focus.down(0, below) }) { Text(tr("Play now").uppercase(), style = Arcade.caps) }
            } else Text(soonPill(e, soon, now), color = Colors.dim, maxLines = 1, modifier = Modifier.background(block(10)).padding(horizontal = 20.dp, vertical = 12.dp))
            Button(onClick = { TitleEntry.episodes = true; onShow(t.show) }, colors = onPictureButton(), scale = FLAT, modifier = (if (soon == null) Modifier else Modifier.focusRequester(first)).then(focus.settled()).hint(HintKind.HERO).focusProperties { down = focus.down(0, below) }) { Text(tr("Episodes").uppercase(), style = Arcade.caps) }
        }
    }
}

@Composable
internal fun InfoText(facts: String, d: io.github.pedrubik2000.kumapie.lang.TitleDifficulty?) {
    Column(Modifier.fillMaxWidth()) {
        MetaLine(facts, 14.sp)
        d?.let { Box(Modifier.padding(top = 6.dp)) { DifficultyLine(it) } }
    }
}

@Composable
internal fun DifficultyLine(d: io.github.pedrubik2000.kumapie.lang.TitleDifficulty) =
    Text(buildAnnotatedString {
        append(tr("Difficulty") + " ")
        withStyle(SpanStyle(color = difficultyColour(d), fontWeight = FontWeight.Bold)) { append("${d.percent}%") }
        append(" · " + d.label)
    }, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
