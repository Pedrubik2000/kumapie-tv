package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.onClick
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.rememberWindowState
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.Stats
import io.github.pedrubik2000.kumapie.data.ahead
import io.github.pedrubik2000.kumapie.data.continueRow
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val SERVER: String = System.getenv("KUMAPIE_SERVER")?.trimEnd('/') ?: "http://127.0.0.1:8769"

fun main(args: Array<String>) {
    kotlin.concurrent.fixedRateTimer("free-skia", daemon = true, period = 10_000) { System.gc() }
    if (args.firstOrNull() == "--shots") return shot(args.drop(1).toTypedArray())
    if (!Single.first()) return
    Look.apply()
    PcHub.start()
    PcSync.start()
    Thread { runCatching { Vlc.factory } }.start()
    application { KumapieWindow("--tray" !in args) }
}

@Composable
private fun androidx.compose.ui.window.ApplicationScope.KumapieWindow(shown: Boolean) {
    var open by remember { mutableStateOf(shown || !Background.on) }
    androidx.compose.runtime.LaunchedEffect(Single.asked) { if (Single.asked > 0) open = true }
    val state = rememberWindowState(width = 1600.dp, height = 900.dp)
    if (Background.on) Tray(TrayIcon, tooltip = "kumapie: syncing", onAction = { open = true }) {
        Item("Open kumapie") { open = true }
        Item("Quit") { exitApplication() }
    }
    if (!open) return
    Window(onCloseRequest = { if (Background.on) { if (fullScreen) toggleFullscreen(); open = false } else exitApplication() }, title = "kumapie", state = state, onPreviewKeyEvent = { e ->
        keys?.invoke(e) == true || e.type == KeyEventType.KeyDown && when {
            e.key == Key.F11 -> { toggleFullscreen(); true }
            e.key == Key.Escape && fullScreen -> { toggleFullscreen(); true }
            else -> false
        }
    }) {
        toggleFullscreen = { fullScreen = !fullScreen; borderless(window, fullScreen) }
        androidx.compose.runtime.LaunchedEffect(Single.asked) {
            if (Single.asked > 0) { window.extendedState = window.extendedState and java.awt.Frame.ICONIFIED.inv(); window.toFront(); window.requestFocus() }
        }
        App()
    }
}

private var restore: Triple<Int, com.sun.jna.platform.win32.WinDef.RECT, Boolean>? = null
private fun borderless(window: java.awt.Frame, on: Boolean) {
    val u = com.sun.jna.platform.win32.User32.INSTANCE
    val hwnd = com.sun.jna.platform.win32.WinDef.HWND(com.sun.jna.Native.getWindowPointer(window))
    val chrome = com.sun.jna.platform.win32.WinUser.WS_CAPTION or com.sun.jna.platform.win32.WinUser.WS_THICKFRAME
    val flags = 0x0020 or 0x0004 or 0x0200
    if (on) {
        val maximized = window.extendedState and java.awt.Frame.MAXIMIZED_BOTH != 0
        if (maximized) window.extendedState = java.awt.Frame.NORMAL
        val r = com.sun.jna.platform.win32.WinDef.RECT().also { u.GetWindowRect(hwnd, it) }
        val style = u.GetWindowLong(hwnd, com.sun.jna.platform.win32.WinUser.GWL_STYLE)
        restore = Triple(style, r, maximized)
        u.SetWindowLong(hwnd, com.sun.jna.platform.win32.WinUser.GWL_STYLE, style and chrome.inv())
        val mi = com.sun.jna.platform.win32.WinUser.MONITORINFO()
        u.GetMonitorInfo(u.MonitorFromWindow(hwnd, com.sun.jna.platform.win32.WinUser.MONITOR_DEFAULTTONEAREST), mi)
        val m = mi.rcMonitor
        u.SetWindowPos(hwnd, null, m.left, m.top, m.right - m.left, m.bottom - m.top, flags)
    } else {
        val (style, r, maximized) = restore ?: return
        u.SetWindowLong(hwnd, com.sun.jna.platform.win32.WinUser.GWL_STYLE, style)
        u.SetWindowPos(hwnd, null, r.left, r.top, r.right - r.left, r.bottom - r.top, flags)
        if (maximized) window.extendedState = java.awt.Frame.MAXIMIZED_BOTH
    }
}

var toggleFullscreen: () -> Unit = {}
var fullScreen by mutableStateOf(false)

var keys: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null

internal sealed interface Screen {
    data class Tabbed(val tab: Tab) : Screen
    data class Title(val show: String, val from: Tab) : Screen
    data class Playing(val show: String, val episode: Episode, val from: Screen) : Screen
    data class StreamTitle(val title: Found, val from: Tab) : Screen
    data class Stream(val pick: StreamPick, val from: Screen) : Screen
}

@Composable
internal fun App(first: Screen = Screen.Tabbed(Tab.HOME)) {
    val settings = remember { Settings(android.content.Context()) }
    val api = remember { Api(SERVER, "pedro") }
    var shows by remember { mutableStateOf<List<Show>?>(null) }
    var stats by remember { mutableStateOf<Stats?>(null) }
    var streams by remember { mutableStateOf<List<Pair<Show, Episode>>>(emptyList()) }
    var mines by remember { mutableStateOf<List<Mine>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var screen by remember { mutableStateOf(first) }
    var hidden by remember { mutableStateOf(ContinueHidden.read(settings.prefs, "")) }
    val scope = rememberCoroutineScope()
    suspend fun reload() {
        while (io.github.pedrubik2000.kumapie.data.Pending.busy) kotlinx.coroutines.delay(50)
        runCatching { api.shows().filter { it.lang == "ja" }.let { withContext(Dispatchers.IO) { Store.local(it) } } }
            .onSuccess { shows = it; error = null }.onFailure { error = it.message ?: "$it" }
        stats = runCatching { api.stats() }.getOrNull()
        dueNow = withContext(Dispatchers.IO) { runCatching { Store.srs.dueCount(System.currentTimeMillis()) }.getOrDefault(0) }
        streams = runCatching { api.going() }.getOrDefault(streams)
    }
    LaunchedEffect(Unit) { anilistLists(settings) { mines = it } }
    val playing = screen is Screen.Playing || screen is Screen.Stream
    LaunchedEffect(playing) { if (!playing || shows == null) reload() }
    fun show(id: String) = shows?.firstOrNull { it.id == id }
    fun play(s: Show, e: Episode) {
        screen = if (s.kind == "stream") Screen.Stream(StreamPick(s.found(), e.id, pickName(s.title, e.number), e.ready), screen)
            else Screen.Playing(s.id, e, screen)
    }
    fun open(s: Show, from: Tab) { screen = if (s.kind == "stream") Screen.StreamTitle(s.found(), from) else Screen.Title(s.id, from) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
    val base = androidx.compose.ui.platform.LocalDensity.current
    val scale = (maxWidth.value / 1600f).coerceIn(1f, 1.6f)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density * scale, base.fontScale)) {
    Box(Modifier.fillMaxSize()) {
        val list = shows
        val s = screen
        when {
            s is Screen.Playing -> show(s.show)?.let { sh ->
                PlayerScreen(api, settings, sh, s.episode,
                    onNext = { next -> screen = s.copy(episode = next) },
                    onClose = { screen = s.from })
            }
            s is Screen.Stream -> StreamPlayer(api, settings, s.pick, onClose = { screen = s.from })
            error != null && list == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Caps("Can't reach the main kumapie", color = Look.ink, size = 16.sp)
                Line(error!!, Look.body.copy(color = Look.muted), Modifier.padding(top = 10.dp, bottom = 18.dp))
                Button("Try again", primary = true) { scope.launch { reload() } }
            }
            list == null -> Caps("Loading…", Modifier.align(Alignment.Center))
            else -> Row(Modifier.fillMaxSize()) {
                val tab = when (s) { is Screen.Tabbed -> s.tab; is Screen.Title -> s.from; is Screen.StreamTitle -> s.from; else -> null }
                Rail(tab) { screen = Screen.Tabbed(it) }
                Box(Modifier.weight(1f).fillMaxSize()) {
                    when (s) {
                        is Screen.Tabbed -> when (s.tab) {
                            Tab.HOME -> Home(api, list, streams, mines, stats, hidden, { hidden = it }, settings, open = { open(it, Tab.HOME) }, openFound = { screen = Screen.StreamTitle(it, Tab.HOME) }, play = ::play)
                            Tab.LIBRARY -> Library(list, mines, open = { open(it, Tab.LIBRARY) }) { screen = Screen.StreamTitle(it, Tab.LIBRARY) }
                            Tab.DISCOVER -> DiscoverScreen(api, settings, mines) { screen = Screen.StreamTitle(it, Tab.DISCOVER) }
                            Tab.REVIEW -> ReviewScreen()
                            Tab.STATS -> StatsScreen()
                            Tab.SETTINGS -> SettingsScreen()
                        }
                        is Screen.Title -> show(s.show)?.let { sh ->
                            TitlePage(api, settings, sh, onBack = { screen = Screen.Tabbed(s.from) }, play = { play(sh, it) },
                                changed = { scope.launch { reload() } })
                        }
                        is Screen.StreamTitle -> StreamTitlePage(api, settings, s.title, onBack = { screen = Screen.Tabbed(s.from) }) { screen = Screen.Stream(it, s) }
                        else -> Unit
                    }
                }
            }
        }
    }
    }
    }
}

private fun hidden(e: Episode) = NoSpoilers.hides(e.watched, e.resume != null)

private fun art(s: Show, e: Episode?) = e?.takeUnless(::hidden)?.thumb?.takeIf { it.isNotEmpty() }
    ?: s.episodes.lastOrNull { it.thumb.isNotEmpty() && !hidden(it) }?.thumb ?: s.poster

private fun label(s: Show, e: Episode) = "Episode ${e.number ?: (s.episodes.indexOfFirst { it.id == e.id } + 1)}"

private fun minutes(seconds: Double): String {
    val m = (seconds / 60).toInt()
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

@Composable
private fun Home(api: Api, shows: List<Show>, streams: List<Pair<Show, Episode>>, mines: List<Mine>, stats: Stats?, hidden: Map<String, Long>,
                 onHidden: (Map<String, Long>) -> Unit, settings: Settings, open: (Show) -> Unit, openFound: (Found) -> Unit, play: (Show, Episode) -> Unit) {
    val row = continueRow(shows, streams)
    val going = ContinueHidden.shown(row, hidden).ifEmpty { if (row.isNotEmpty()) emptyList() else shows.firstNotNullOfOrNull { s -> ahead(s).firstOrNull()?.let { s to it } }?.let { listOf(it) }.orEmpty() }
    var menu by remember { mutableStateOf<String?>(null) }
    var removed by remember { mutableStateOf<Show?>(null) }
    LaunchedEffect(removed) { if (removed != null) { kotlinx.coroutines.delay(5_000); removed = null } }
    fun actions(s: Show, e: Episode) = listOf("Open title page" to { open(s) },
        "Remove from Continue watching" to { removed = s; onHidden(ContinueHidden.hide(settings.prefs, "", s, e)) })
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        going.firstOrNull()?.let { (s, e) -> item("hero") { 
            Hero(api, s, e, stats, open = { open(s) }, play = { play(s, e) }, menu = menu == "hero", onMenu = { menu = if (it) "hero" else null }, actions = actions(s, e)) } }
        if (going.size > 1) item("continue") {
            Section("Continue watching", "${going.size - 1} more")
            DragRow {
                items(going.drop(1), key = { it.second.id }) { (s, e) ->
                    Box {
                        WideCard(api, s, e, onMenu = { menu = e.id }) { play(s, e) }
                        if (menu == e.id) ContinueMenu(s, e, { menu = null }, actions(s, e))
                    }
                }
            }
        }
        listOf("Watching on AniList" to mines.filter { it.watching }, "Planning" to mines.filter { it.status == "PLANNING" }).forEach { (name, list) ->
            val found = list.mapNotNull { m -> m.found()?.let { m to it } }.distinctBy { it.second.id }
            if (found.isNotEmpty()) item(name) {
                Section(name, "${found.size}")
                DragRow {
                    items(found, key = { it.second.id }) { (m, f) -> Tile(f.shownName, m.cover, mineLine(m), Modifier.width(140.dp), caption = false) { openFound(f) } }
                }
            }
        }
        val rest = shows.sortedByDescending { sh -> sh.episodes.maxOfOrNull { it.resumedAt } ?: 0 }
        if (rest.isNotEmpty()) item("shows") {
            Section("On this PC", "${rest.size}")
            DragRow {
                items(rest, key = { it.id }) { s -> Tile(s.shown, s.poster, pcLine(s), Modifier.width(140.dp), caption = false) { open(s) } }
            }
        }
    }
    removed?.let { s ->
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Look.accent))
            Row(Modifier.padding(start = 48.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Line("${s.shown} removed from Continue watching", Look.body, Modifier.weight(1f))
                Caps("Undo", Modifier.clicks { removed = null; onHidden(ContinueHidden.unhide(settings.prefs, "", s.id)) }.padding(horizontal = 16.dp, vertical = 16.dp), Look.ink, 14.sp)
            }
        }
    }
    }
}

@Composable
private fun ContinueMenu(s: Show, e: Episode, onDismiss: () -> Unit, actions: List<Pair<String, () -> Unit>>, below: Boolean = false) {
    val drop = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.roundToPx() }
    Popup(alignment = if (below) Alignment.TopStart else Alignment.BottomStart, offset = androidx.compose.ui.unit.IntOffset(0, if (below) drop else 0), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(Modifier.width(320.dp).background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                Line(s.shown, Look.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), Modifier.weight(1f, fill = false))
                Line(label(s, e), Look.mono)
            }
            actions.forEach { (name, run) -> Line(name, Look.body, Modifier.fillMaxWidth().background(block(6)).clicks { onDismiss(); run() }.padding(horizontal = 16.dp, vertical = 11.dp)) }
        }
    }
}

@Composable
private fun Section(title: String, count: String, extra: @Composable () -> Unit = {}) = Row(Modifier.padding(start = 48.dp, top = 28.dp, bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
    Caps(title, color = Look.ink, size = 13.sp)
    Line(count, Look.mono.copy(color = Look.accent))
    Spacer(Modifier.width(8.dp))
    extra()
}

@Composable
private fun Hero(api: Api, s: Show, e: Episode, stats: Stats?, open: () -> Unit, play: () -> Unit, menu: Boolean, onMenu: (Boolean) -> Unit, actions: List<Pair<String, () -> Unit>>) {
    val look = showArt(s, api, art(s, e))
    BoxWithConstraints(Modifier.fillMaxWidth().height(470.dp)) {
        UrlImage(look.banner.replace("/t/p/w780/", "/t/p/original/"), Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).fillMaxSize().fadeLeftAndDown(), Alignment.TopCenter)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 26.dp).widthIn(max = 720.dp)) {
            Caps("Continue watching", color = Look.accent)
            Box(Modifier.padding(top = 8.dp).clicks(open)) {
                LogoOr(look.logo, Modifier.width(420.dp).height(150.dp)) { Line(s.shown, Look.mincho(46.sp)) }
            }
            Line(listOfNotNull(label(s, e), resumeLine(e), "${s.episodes.size} episodes".takeIf { s.kind != "stream" }).joinToString(" · "), Look.mono.copy(color = Look.ink), Modifier.padding(top = 8.dp))
            e.resume?.takeIf { e.duration > 0 }?.let { Progress((it / e.duration).toFloat(), Modifier.padding(top = 10.dp).width(260.dp)) }
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Resume", primary = true, icon = "▶", onClick = play)
                Button("Episodes", onClick = open)
                Box {
                    Button("⋯") { onMenu(true) }
                    if (menu) ContinueMenu(s, e, { onMenu(false) }, actions, below = true)
                }
            }
        }
        stats?.let { st ->
            val ja = st.langs["ja"]
            Line(listOfNotNull("${minutes(st.today)} today", "${minutes(st.week)} last 7 days", ja?.let { "${String.format(java.util.Locale.ROOT, "%.1f h", it.total / 3600)} in total" },
                ja?.let { "${it.known} words known" }).joinToString("  ·  "), Look.mono.copy(color = Look.accent), Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 30.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(api: Api, s: Show, e: Episode, onMenu: () -> Unit, onClick: () -> Unit) {
    val look = showArt(s, api, art(s, e))
    Column(Modifier.width(280.dp).clicks(onClick).onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onMenu)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            UrlImage(look.banner, Modifier.fillMaxSize(), Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
            Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                LogoOr(look.logo, Modifier.width(176.dp).height(52.dp)) { Line(s.shown, Look.mincho(19.sp)) }
            }
            e.resume?.takeIf { e.duration > 0 }?.let { Progress((it / e.duration).toFloat(), Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
        }
        Line("${label(s, e)} · ${resumeLine(e)}", Look.mono, Modifier.padding(top = 8.dp))
    }
}

private fun pcLine(s: Show) = ahead(s).size.let { left -> if (left == 0) "Finished" else "Ep ${s.episodes.size - left + 1} / ${s.episodes.size} · On this PC" }

private fun mineLine(m: Mine) = "Ep ${m.progress}" + (m.episodes?.let { " / $it" } ?: "")

@Composable
internal fun Tile(name: String, poster: String, line: String, modifier: Modifier, caption: Boolean, onClick: () -> Unit) {
    Column(modifier.clicks(onClick)) {
        UrlImage(poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Line(name, Look.mincho(16.sp), Modifier.align(Alignment.Center).padding(10.dp), maxLines = 3)
        }
        if (caption) Line(name, Look.body.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, lineHeight = 18.sp, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)), Modifier.padding(top = 8.dp))
        Line(line, Look.mono, Modifier.padding(top = if (caption) 2.dp else 8.dp))
    }
}

private enum class Filter(val label: String) { ALL("All"), WATCHING("Watching"), PLANNING("Planning"), COMPLETED("Completed"), PC("On this PC") }

private enum class Sort(val label: String) { RECENT("Recently watched"), TITLE("Title"), SCORE("Score") }

private class Entry(val key: String, val name: String, val other: String, val poster: String, val line: String, val filters: Set<Filter>, val watchedAt: Long = 0,
                    val score: Int = 0, val format: String = "", val genres: List<String> = emptyList(), val open: () -> Unit)

@Composable
private fun DropPick(name: String, value: String?, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clicks { open = !open }.background(if (value != null && name != "Sort") Look.accent else block(10)).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Line((if (value == null) name else "$name · $value").uppercase() + " ▾", Look.caps(11.sp, if (value != null && name != "Sort") Color.Black else Look.ink, true))
        }
        if (open) Popup(alignment = Alignment.TopStart, offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }),
            onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            Column(Modifier.width(220.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState()).background(Color.Black)
                .drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
                options.forEach { (label, pick) -> Line(label, Look.body, Modifier.fillMaxWidth().clicks { open = false; pick() }.padding(horizontal = 16.dp, vertical = 9.dp)) }
            }
        }
    }
}

@Composable
private fun Library(shows: List<Show>, mines: List<Mine>, open: (Show) -> Unit, openFound: (Found) -> Unit) {
    val entries = remember(shows, mines) {
        mines.mapNotNull { m ->
            val f = m.found() ?: return@mapNotNull null
            val list = when { m.watching -> Filter.WATCHING; m.status == "PLANNING" -> Filter.PLANNING; m.status == "COMPLETED" -> Filter.COMPLETED; else -> null }
            Entry(f.id, f.shownName, m.romaji, m.cover, mineLine(m), setOfNotNull(Filter.ALL, list), score = m.average, format = m.format, genres = m.genres) { openFound(f) }
        } + shows.map { s -> Entry(s.id, s.shown, s.title, s.poster, pcLine(s), setOf(Filter.ALL, Filter.PC), watchedAt = s.episodes.maxOfOrNull { it.resumedAt } ?: 0) { open(s) } }
    }.sortedBy { e -> listOf(Filter.WATCHING, Filter.PC, Filter.PLANNING, Filter.COMPLETED).indexOfFirst { it in e.filters }.let { if (it < 0) 9 else it } }.distinctBy { it.key }
    var filter by remember { mutableStateOf(Filter.ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.RECENT) }
    var format by remember { mutableStateOf<String?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    val active = filter != Filter.ALL || query.isNotBlank() || format != null || genre != null
    val shown = entries.filter { filter in it.filters && (query.isBlank() || it.name.contains(query, true) || it.other.contains(query, true)) &&
        (format == null || it.format == format) && (genre == null || genre in it.genres) }.let { list ->
        when (sort) {
            Sort.RECENT -> list.sortedByDescending { it.watchedAt }
            Sort.TITLE -> list.sortedBy { it.name.lowercase() }
            Sort.SCORE -> list.sortedByDescending { it.score }
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Library", color = Look.ink, size = 20.sp)
            Spacer(Modifier.width(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Filter.entries.forEach { f ->
                    val on = f == filter
                    Row(Modifier.clicks { filter = f }.background(if (on) Look.accent else block(10)).padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Line(f.label.uppercase(), Look.caps(11.sp, if (on) Color.Black else Look.ink, true))
                        Line("${entries.count { f in it.filters }}", Look.mono.copy(color = if (on) Color.Black else Look.muted, fontSize = 11.sp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            BasicTextField(query, { query = it }, singleLine = true, textStyle = Look.body, cursorBrush = SolidColor(Look.accent),
                modifier = Modifier.width(260.dp).background(block(8)).padding(horizontal = 12.dp, vertical = 9.dp),
                decorationBox = { inner -> Box { if (query.isEmpty()) Line("Search your shows", Look.body.copy(color = Look.muted)); inner() } })
            Spacer(Modifier.width(8.dp))
            DropPick("Sort", sort.label, Sort.entries.map { it.label to { sort = it } })
        }
        val formats = remember(entries) { entries.map { it.format }.filter { it.isNotEmpty() }.distinct().sorted() }
        val genres = remember(entries) { entries.flatMap { it.genres }.distinct().sorted() }
        if (formats.isNotEmpty()) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            DropPick("Format", format, listOf("Any" to { format = null }) + formats.map { it to { format = it } })
            DropPick("Genre", genre, listOf("Any" to { genre = null }) + genres.map { it to { genre = it } })
        }
        if (shown.isEmpty()) Column(Modifier.padding(top = 40.dp)) {
            Caps(when { !active -> "Nothing here yet"; query.isNotBlank() -> "No show matches \"$query\""; else -> "Nothing here with these filters" })
            if (active) Button("Clear filters", Modifier.padding(top = 14.dp), primary = true) { filter = Filter.ALL; query = ""; format = null; genre = null }
        }
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(shown, key = { it.key }) { e -> Tile(e.name, e.poster, e.line, Modifier, caption = true, onClick = e.open) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TitlePage(api: Api, settings: Settings, s: Show, onBack: () -> Unit, play: (Episode) -> Unit, changed: () -> Unit) {
    val scope = rememberCoroutineScope()
    val next = continueRow(listOf(s)).firstOrNull()?.second ?: ahead(s).firstOrNull() ?: s.episodes.firstOrNull()
    var menu by remember(s.id) { mutableStateOf<Episode?>(null) }
    var failed by remember(s.id) { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        keys = { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { if (aniListOpen) aniListOpen = false else if (menu != null) menu = null else if (fullScreen) toggleFullscreen() else onBack(); true } else false }
        onDispose { keys = null }
    }
    Box(Modifier.fillMaxSize()) {
        UrlImage(art(s, next), Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).height(560.dp).fadeLeftAndDown(), Alignment.TopCenter)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 28.dp, bottom = 40.dp)) {
            item("top") {
                Column(Modifier.padding(start = 48.dp).widthIn(max = 680.dp)) {
                    Box(Modifier.clicks(onBack).background(block(14)).padding(horizontal = 12.dp, vertical = 6.dp)) { Line("←", Look.body.copy(fontSize = 16.sp)) }
                    Line(s.shown, Look.mincho(44.sp), Modifier.padding(top = 60.dp))
                    val mins = s.episodes.firstOrNull()?.duration?.let { (it / 60).toInt() }?.takeIf { it > 0 }
                    Line(listOfNotNull(s.year?.toString(), mins?.let { "$it min" }, "${s.episodes.size} episodes", "${ahead(s).size} left").joinToString(" · "),
                        Look.mono.copy(color = Look.ink), Modifier.padding(top = 10.dp))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        next?.let { e -> Button(if (e.resume != null) "Resume ${label(s, e)}" else "Play ${label(s, e)}", primary = true, icon = "▶") { play(e) } }
                    }
                    AniListLine(settings, s.id, Modifier.padding(top = 12.dp))
                    failed?.let { Line("Couldn't change it: $it", Look.body.copy(color = io.github.pedrubik2000.kumapie.ui.Colors.unknown), Modifier.padding(top = 12.dp)) }
                    if (s.description.isNotBlank()) Line(s.description, Look.body.copy(lineHeight = 21.sp), Modifier.padding(top = 18.dp), maxLines = 5)
                }
            }
            item("eps") {
                Section("Episodes", "${s.episodes.size}") { SpoilerSwitch() }
                DragRow {
                    items(s.episodes, key = { it.id }) { e ->
                        Box {
                            EpisodeCard(e, e.id == next?.id, Modifier.onClick { play(e) }
                                .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { menu = e })
                            if (menu?.id == e.id) EpisodeMenu(e.watched, onDismiss = { menu = null }) {
                                menu = null
                                scope.launch { runCatching { api.mark(listOf(e.id), !e.watched) }.onSuccess { failed = null; changed() }.onFailure { failed = it.message ?: "$it" } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(e: Episode, isNext: Boolean, modifier: Modifier) {
    Column(modifier.width(250.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            UrlImage(e.thumb, Modifier.fillMaxSize().spoiler(hidden(e)))
            when {
                isNext -> Tag("▶", Look.accent, Modifier.align(Alignment.TopStart))
                e.watched -> Tag("✓", Color.Black, Modifier.align(Alignment.TopStart), Look.ink)
            }
            e.resume?.takeIf { e.duration > 0 && !e.watched }?.let { Progress((it / e.duration).toFloat(), Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
        }
        Caps(e.title, Modifier.padding(top = 8.dp), Look.ink, 12.sp)
        Line(listOf("On this PC", "${(e.duration / 60).toInt().coerceAtLeast(1)} min", e.episodeTitle.takeUnless { hidden(e) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
            Look.mono, Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun EpisodeMenu(watched: Boolean, onDismiss: () -> Unit, toggle: () -> Unit) {
    Popup(alignment = Alignment.BottomStart, onDismissRequest = onDismiss, properties = androidx.compose.ui.window.PopupProperties(focusable = true), content = {
        Column(Modifier.width(220.dp).background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
            Line(if (watched) "Mark as not watched" else "Mark as watched", Look.body,
                Modifier.fillMaxWidth().clicks(toggle).padding(horizontal = 16.dp, vertical = 9.dp))
        }
    })
}
