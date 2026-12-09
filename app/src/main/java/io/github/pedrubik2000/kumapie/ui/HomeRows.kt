package io.github.pedrubik2000.kumapie.ui

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.data.streamFound
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SETTLE_FRAMES = 2
private const val ROTATE_MS = 8_000L
private val ROWS_TOP_TALL = 452.dp
private val ROWS_TOP_SHORT = 24.dp

internal fun rowsTop(tall: Boolean) = if (tall) ROWS_TOP_TALL else ROWS_TOP_SHORT
private val ROW_PADDING = PaddingValues(start = RAIL, end = PIN_END, top = 12.dp, bottom = 24.dp)
private val SLOT_PADDING = PaddingValues(start = RAIL + SLOT_PIN, end = PIN_END, top = 12.dp, bottom = 24.dp)
private val ROW_GAP = 6.dp

@Stable
internal class RowCtx(
    val d: HomeData, val focus: HomeFocus, val api: Discovery, val levels: Levels?, val first: FocusRequester, val below: FocusRequester,
    val toTop: () -> Unit, val scrollTo: (Int) -> Unit, val onShow: (Show) -> Unit, val onPlay: (Show, Episode) -> Unit, val onDiscovered: (Found) -> Unit, val onLogin: () -> Unit, val rail: Map<String, FocusRequester>, val keep: () -> Boolean,
    val onMenu: (ContinueMenu) -> Unit,
) {
    fun open(s: Show, e: Episode, index: Int) = if (s.id !in d.soon) { focus.leaving(0, index, s.id); onPlay(s, e) } else title(s, e, index)

    fun title(s: Show, e: Episode, index: Int) {
        focus.leaving(0, index, s.id)
        if (s.kind == "stream") onDiscovered(streamFound(s, e)) else onShow(s)
    }

    fun card(row: Int, index: Int, key: Any, target: () -> HeroTarget?): Modifier {
        var m: Modifier = Modifier.onFocusChanged { if (it.isFocused) { target()?.let { t -> focus.target = t }; val moved = focus.row != row; focus.row = row; focus.reached(row, index); if (moved) scrollTo(row) } }
        m = m.then(focus.card(row, key))
        if (index == 0 && row == 0) m = m.focusRequester(if (d.going.isEmpty()) first else below)
        if (index == 0) m = m.then(focus.start(d.names.getOrNull(row) ?: row))
        if (row == 0 && d.going.isNotEmpty()) m = m.onPreviewKeyEvent { e ->
            (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp).also { if (it) toTop() }
        }
        return m
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NetflixHomeBody(d: HomeData, focus: HomeFocus, api: Discovery, levels: Levels?, first: FocusRequester, railFocus: Map<String, FocusRequester>,
                      onShow: (Show) -> Unit, onPlay: (Show, Episode) -> Unit, onDiscovered: (Found) -> Unit, onLogin: () -> Unit, onDiscover: () -> Unit,
                      onHide: (Show, Episode) -> Unit = { _, _ -> }, onUnhide: (Show) -> Unit = {}, onPlayNow: (Show, Episode) -> Unit = onPlay, held: () -> Boolean) {
    val list = rememberLazyListState(cacheWindow = LazyLayoutCacheWindow(ahead = 200.dp, behind = 200.dp))
    val scope = rememberCoroutineScope()
    val rowsAt = animateDpAsState(rowsTop(focus.tall), tween(GROW_MS, easing = FastOutSlowInEasing), label = "rows")
    val below = remember { FocusRequester() }
    val toTop = {
        focus.target = d.top
        focus.folded = d.going.isEmpty() && d.names.isNotEmpty()
        focus.memory.last = null
        scope.launch { runCatching { list.scrollToItem(0) }; first.focusSoon(); runCatching { list.scrollToItem(0) } }
        Unit
    }
    SideEffect { focus.toTop = toTop; focus.scope = scope }
    var menu by remember { mutableStateOf<ContinueMenu?>(null) }
    var removed by remember { mutableStateOf<Removed?>(null) }
    var picture by remember { mutableStateOf<PictureAsk?>(null) }
    val pendingUp = remember { BooleanArray(1) }
    val ctx = remember(d, levels) { RowCtx(d, focus, api, levels, first, below, toTop, { i -> scope.launch { runCatching { list.animateScrollToItem(i) } }; Unit }, onShow, onPlay, onDiscovered, onLogin, railFocus, { menu != null || picture != null }) { menu = it } }
    KnowIds(levels, d.all)
    AskLevels(levels, d.askRows, focus)
    topEffects(d, focus, api, first)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown) focus.rotate = false
        val r = removed
        val fresh = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0
        if (undoKey(e) && fresh) pendingUp[0] = false
        if (!undoKey(e)) false
        else if (pendingUp[0]) { if (e.type == KeyEventType.KeyUp) pendingUp[0] = false; true }
        else if (r != null && e.type == KeyEventType.KeyDown) {
            pendingUp[0] = true; removed = null; focus.removed = null; focus.memory.last = null; onUnhide(r.show); scope.launch { focus.bring(0, r.index, r.show.id) }; true
        } else false
    }) {
        HomeHero(focus, d.warm, d.fresh, api, first, below, d.names.isEmpty(), !d.loggedIn || d.library.any { it.second.isNotEmpty() }, onPlayNow, onShow, onDiscover, onDiscovered)
        CompositionLocalProvider(LocalBringIntoViewSpec provides HeadingFirst) {
            LazyColumn(Modifier.fillMaxSize().rowsBelowHero(rowsAt).backToTop(ctx, list, toTop), state = list, contentPadding = PaddingValues(bottom = 240.dp)) { homeRows(ctx) }
        }
        menu?.let { m ->
            ContinueMenuView(m, onRemove = {
                val next = if (m.index + 1 < d.going.size) m.index + 1 else m.index - 1
                focus.removed = "0:${m.show.id}"; focus.memory.last = d.going.getOrNull(next)?.let { focus.spot(0, next.coerceAtMost(m.index), it.first.id) }
                menu = null
                removed = Removed(m.show, m.episode, m.index)
                onHide(m.show, m.episode)
            }, onOpen = { menu = null; ctx.title(m.show, m.episode, m.index) }, onCancel = {
                menu = null
                scope.launch { withFrameNanos { }; focus.refocus(0, m.show.id) }
            }, onPicture = { menu = null; picture = PictureAsk(m.show, m.episode, m.index) })
        }
        picture?.let { p -> ChangePictureBand(p, api) { picture = null; scope.launch { withFrameNanos { }; focus.refocus(0, p.show.id) } } }
        removed?.let { RemovedToast(it) { removed = null } }
    }
    LaunchedEffect(d.going) {
        val rail = takeRailLast()?.let { railFocus[it] }
        if (rail != null) { focus.memory.last = null; rail.focusSoon() } else if (!focus.restore(list)) {
            repeat(SETTLE_FRAMES) { withFrameNanos { } }
            if (!held()) toTop()
        }
    }
}

@Composable
private fun topEffects(d: HomeData, focus: HomeFocus, api: Discovery, first: FocusRequester) {
    LaunchedEffect(d.top) { focus.target.let { t -> if (t == null || t is ResumeTarget || (t is ListTarget && t != d.pick)) focus.target = d.top } }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(d) { prepareHome(context, d, api) }
    LaunchedEffect(focus.rotate, focus.tall, focus.target, d) {
        val at = d.rotation.indexOfFirst { it.key == focus.target?.key }
        if (!focus.rotate || !focus.tall || at < 0 || d.rotation.size < 2) return@LaunchedEffect
        delay(ROTATE_MS)
        if (focus.topHasFocus) focus.scope?.launch { first.focusSoon() }
        focus.target = d.rotation[(at + 1) % d.rotation.size]
    }
}

private fun Modifier.rowsBelowHero(rowsAt: State<Dp>): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight - ROWS_TOP_SHORT.roundToPx()).coerceAtLeast(0)))
    layout(p.width, c.maxHeight) { p.place(0, rowsAt.value.roundToPx().coerceAtMost(c.maxHeight)) }
}

private fun Modifier.backToTop(ctx: RowCtx, list: LazyListState, toTop: () -> Unit): Modifier = onKeyEvent {
    val scrolled = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0
    val inRows = ctx.d.going.isNotEmpty() && !ctx.focus.tall
    if (it.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK || !(scrolled || inRows)) return@onKeyEvent false
    if (it.type == KeyEventType.KeyUp) toTop()
    true
}

private fun LazyListScope.homeRows(c: RowCtx) {
    val names = c.d.names
    if (c.d.going.isNotEmpty()) goingRow(c, rowNav(names, 0))
    if (c.d.watching.isNotEmpty()) minesRow(c, "watching", tr("Watching on AniList"), names.indexOf(tr("Watching on AniList")), c.d.watching, true)
    if (c.d.planning.isNotEmpty()) minesRow(c, "planning", tr("Planning on AniList"), names.indexOf(tr("Planning on AniList")), c.d.planning, false)
    if (!c.d.loggedIn) loginRow(c)
    libraryRows(c)
}

@Composable
private fun RowHead(label: String, nav: RowNav?, focus: HomeFocus, first: Boolean) {
    val pillLine = with(LocalDensity.current) { (rowsTop(focus.tall) + HINT_ROOM).toPx() }
    var inBand by remember { mutableStateOf(first) }
    val railNamed by remember { derivedStateOf { Hints.shown?.isRail == true } }
    val reserve = if ((rememberHintRoom() > 0.dp || railNamed) && inBand) HINT_PILL_WIDTH else 0.dp
    Row(Modifier.onGloballyPositioned { (it.positionInRoot().y < pillLine).let { b -> if (b != inBand) inBand = b } }.padding(start = RAIL, top = 8.dp, end = reserve),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
        HeadingCaps(label, Modifier.alignByBaseline())
        nav?.let { n ->
            Row(Modifier.weight(1f, fill = false).alignByBaseline()) {
                Text(n.position, color = Arcade.accent, fontSize = 16.sp, fontFamily = LookFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline())
                n.up?.let { Text("▲ $it", color = Colors.dim, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().dropIfTooWide().padding(start = 16.dp)) }
                n.down?.let { Text("▼ $it", color = Colors.dim, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().dropIfTooWide().padding(start = 16.dp)) }
            }
        }
    }
}

private fun LazyListScope.goingRow(c: RowCtx, nav: RowNav?) = item(key = "going") {
    val going = c.d.going
    WithTvScroll { Column {
        RowHead(tr("Continue watching"), nav, c.focus, true)
        val state = remember(going) { LazyListState().also { c.focus.rows[0] = it } }
        BoxedRow(c, 0, going.map { it.first.id }, { going[it].second.id }, { going[it].first.id }, state) { i, home, key, copy ->
            val (s, e) = going[home]
            val target = { ContinueTarget(s, e, home, going.size, c.d.mineFor(s, e)) }
            val hold = rememberOpenOnRelease { c.onMenu(ContinueMenu(s, e, home)) }
            val card = @Composable {
                HomeCard(s.poster, s.id, { f -> cardBanner(s.id, s.poster, if (e.id == s.id) "movie" else "series", c.api, f && s.kitsuId() != null) }, shortTitle(s.shown),
                    e.duration.takeIf { it > 0 }?.let { ((e.resume ?: 0.0) / it).toFloat() }, HintKind.CONTINUE, c.card(0, i, key, target).then(hold.key).then(copy),
                    { TargetInfo(remember { target() }, c.levels) }, { heroLogo(remember { target() }, c.api) }, onLongClick = hold::arm) { c.open(s, e, home) }
            }
            if (i == c.d.soonFrom) SoonDivider(card) else card()
        }
    } }
}

@Composable
private fun BoxedRow(c: RowCtx, at: Int, keys: List<Any>, itemKey: (Int) -> Any, boxKey: (Int) -> String, state: LazyListState, item: @Composable (i: Int, home: Int, key: Any, copy: Modifier) -> Unit) {
    c.focus.rowKeys[at] = keys
    val n = keys.size
    val total = if (loopsSeamless(n)) n + minOf(LOOP_TAIL, n) else n
    val slot = remember { Slot() }
    val context = androidx.compose.ui.platform.LocalContext.current
    SlotRow(slot, c.keep) {
        LazyRow(c.focus.straight(at).drawWithContent { clipRect(left = (if (slot.shown(c.keep) != null) RAIL + WIDE_W else RAIL).toPx()) { this@drawWithContent.drawContent() } }, state = state,
            horizontalArrangement = Arrangement.spacedBy(ROW_GAP), contentPadding = if (slot.shown(c.keep) != null) SLOT_PADDING else ROW_PADDING) {
            items(total, key = { i -> if (i < n) itemKey(i) else "loop$i" }) { i ->
                val home = i % n
                val copy = if (i == 0) Modifier.focusProperties { c.rail.values.firstOrNull()?.let { left = it } } else if (i < n) Modifier else Modifier.onFocusChanged { if (it.isFocused) c.focus.scope?.launch { withFrameNanos { }; while (state.isScrollInProgress) withFrameNanos { }; c.focus.wrap(at, home) } }
                val ahead = Modifier.onFocusChanged {
                    if (!it.isFocused) return@onFocusChanged
                    if (slot.shown(c.keep) != null) c.focus.scope?.launch { runCatching { state.scrollToItem(i) } }
                    for (d in BOX_AHEAD) prefetchBox(context, boxKey((home + d).mod(n)))
                }
                item(i, home, if (i < n) keys[i] else "loop$i", copy.then(ahead))
            }
        }
    }
}

@Composable
private fun SoonDivider(card: @Composable () -> Unit) = Box {
    card()
    Text(tr("Coming soon").uppercase(), color = Colors.dim, fontSize = 12.sp, style = Arcade.caps, letterSpacing = 3.sp, maxLines = 1, softWrap = false,
        modifier = Modifier.align(Alignment.TopStart).offset(y = (-16).dp))
}

private fun LazyListScope.minesRow(c: RowCtx, key: String, label: String, row: Int, mines: List<io.github.pedrubik2000.kumapie.data.Mine>, watching: Boolean) = item(key = key) {
    WithTvScroll { Column {
        RowHead(label, rowNav(c.d.names, row), c.focus, row == 0)
        val state = remember(mines) { LazyListState().also { c.focus.rows[row] = it } }
        BoxedRow(c, row, mines.map { it.anilistId }, { mines[it].anilistId }, { "kitsu:${mines[it].kitsuId}" }, state) { i, home, key, copy ->
            val m = mines[home]
            val target = { ListTarget(m) }
            HomeCard(m.cover, "kitsu:${m.kitsuId}", { f -> cardBanner("kitsu:${m.kitsuId}", m.banner.ifEmpty { m.cover }, "series", c.api, f) }, m.shown(),
                m.episodes?.takeIf { watching && it > 0 }?.let { m.progress.toFloat() / it }, HintKind.COVER, c.card(row, i, key, target).then(copy),
                { TargetInfo(remember { target() }, c.levels) }, { heroLogo(remember { target() }, c.api) }) { c.focus.leaving(row, home, m.anilistId); c.onDiscovered(m.found()) }
        }
    } }
}

@Composable
private fun loopsSeamless(n: Int): Boolean {
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return n > 1 && RAIL + WIDE_W + (POSTER_W + ROW_GAP) * (n - 1) > screen
}

private const val LOOP_TAIL = 8
private val BOX_AHEAD = listOf(-1, 1, 2)

private fun LazyListScope.loginRow(c: RowCtx) = item(key = "login") {
    LoginLine(Modifier.padding(start = RAIL, top = 16.dp, bottom = 16.dp),
        (if (c.d.names.isEmpty()) Modifier.focusRequester(c.below) else Modifier).onFocusChanged { if (it.isFocused) { c.focus.row = c.d.names.size; c.focus.folded = true; c.focus.rowAt = -1; c.scrollTo(c.d.names.size) } }
            .then(c.focus.start(LOGIN_START)), c.onLogin)
}

@Composable
internal fun LoginLine(modifier: Modifier, button: Modifier, onLogin: () -> Unit) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Log in with AniList to see your lists here"), color = Colors.text, fontSize = 20.sp)
        Button(onClick = onLogin, modifier = button) { Text(tr("Log in").uppercase(), style = Arcade.caps) }
    }

private fun LazyListScope.libraryRows(c: RowCtx) {
    val shows = c.d.library.filter { it.second.isNotEmpty() }
    shows.forEachIndexed { r, (label, list) ->
        item(key = "kind-$r") {
            val row = c.d.names.size + r
            val at = row + if (c.d.loggedIn) 0 else 1
            val state = remember(list) { LazyListState().also { c.focus.rows[at] = it } }
            WithTvScroll { Column {
                HeadingCaps(label, Modifier.padding(start = RAIL))
                BoxedRow(c, at, list.map { it.id }, { list[it].id }, { list[it].id }, state) { i, home, key, copy ->
                    val s = list[home]
                    val start = c.d.names.isEmpty() && c.d.loggedIn && r == 0 && i == 0
                    HomeCard(s.poster, s.id, { f -> cardBanner(s.id, s.poster, if (s.episodes.singleOrNull()?.id == s.id) "movie" else "series", c.api, f && s.kitsuId() != null) }, shortTitle(s.shown), null, HintKind.COVER,
                        (if (start) Modifier.focusRequester(c.below) else Modifier).onFocusChanged { if (it.isFocused) { c.focus.row = row; c.focus.reached(at, i); c.scrollTo(at) } }
                            .then(c.focus.card(at, key)).then(if (i == 0) c.focus.start(label) else Modifier).then(copy),
                        { InfoText(factLine(episodesText(s.episodes.size), s.year?.toString()), c.levels?.of(s.kitsuId())) }) { c.focus.leaving(at, home, s.id); c.onShow(s) }
                }
            } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private val HeadingFirst = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WithTvScroll(content: @Composable () -> Unit) {
    val start = with(LocalDensity.current) { (RAIL + SLOT_PIN).toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(start) { PinScroll(start) }, content = content)
}

@OptIn(ExperimentalFoundationApi::class)
private class PinScroll(private val start: Float) : BringIntoViewSpec {
    override val scrollAnimationSpec = TvScroll.scrollAnimationSpec
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - start
}

private fun Modifier.dropIfTooWide(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxHeight = constraints.maxHeight))
    if (placeable.width > constraints.maxWidth) layout(0, 0) {} else layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
