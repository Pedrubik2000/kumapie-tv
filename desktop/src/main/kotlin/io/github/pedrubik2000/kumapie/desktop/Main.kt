package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.RdAccount

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.AnimeLink
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.goingThatExist
import io.github.pedrubik2000.kumapie.data.shown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


fun main(args: Array<String>) {
    kotlin.concurrent.fixedRateTimer("free-skia", daemon = true, period = 10_000) { System.gc() }
    if (args.firstOrNull() == "--shots") return shot(args.drop(1).toTypedArray())
    if (!Single.first(args.firstNotNullOfOrNull(AnimeLink::id))) return
    logToFile()
    LinkScheme.register()
    Runtime.getRuntime().addShutdownHook(Thread(::endChildren, "end-children"))
    Look.apply()
    Setup.open = Setup.due(Settings(android.content.Context()))
    PcHub.start()
    PcSync.start()
    Thread({ kotlinx.coroutines.runBlocking { RdAccount.keepFresh(Settings(android.content.Context())) } }, "rd-renew").apply { isDaemon = true }.start()
    LoopbackCards.start()
    Hd.start()
    Japanese.keepFresh()
    Thread { runCatching { Vlc.factory } }.start()
    application { KumapieWindow("--tray" !in args) }
}

internal val logFile get() = java.io.File(android.content.Context.dataDir, "log.txt")
private const val LOG_MAX = 2L shl 20
private const val LOG_CAP = LOG_MAX * 5
private const val LINE_MAX = 8192

internal class LogOut(private val file: java.io.File, private val cap: Long = LOG_CAP, private val home: String = System.getProperty("user.home").orEmpty()) : java.io.OutputStream() {
    private var out = java.io.FileOutputStream(file, true)
    private val line = java.io.ByteArrayOutputStream()

    @Synchronized override fun write(b: Int) { if (b == '\n'.code) writeLine() else { line.write(b); if (line.size() > LINE_MAX) writeLine() } }

    private fun writeLine() {
        val text = io.github.pedrubik2000.kumapie.lang.CrashReports.scrub(line.toString(Charsets.UTF_8).trimEnd('\r'))
            .let { if (home.length > 3) it.replace(home, "%USERPROFILE%", ignoreCase = true).replace(home.replace('\\', '/'), "%USERPROFILE%", ignoreCase = true) else it }
        line.reset()
        if (file.length() >= cap) {
            out.close()
            runCatching { java.nio.file.Files.move(file.toPath(), java.io.File(file.parentFile, "log.old.txt").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
            out = java.io.FileOutputStream(file, true)
        }
        if (file.length() < cap) { out.write((text + "\n").toByteArray(Charsets.UTF_8)); out.flush() }
    }
}

private fun logToFile() = runCatching {
    val f = logFile.apply { parentFile.mkdirs() }
    if (f.length() > LOG_MAX) runCatching { java.nio.file.Files.move(f.toPath(), java.io.File(f.parentFile, "log.old.txt").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
    val out = java.io.PrintStream(LogOut(f), true, Charsets.UTF_8)
    System.setOut(out)
    System.setErr(out)
    println("--- kumapie ${System.getProperty("jpackage.app-version") ?: "dev"} started ${java.time.LocalDateTime.now()} on ${System.getProperty("os.name")} ${System.getProperty("os.version")}")
}

private const val CHILD_GRACE_MS = 1_500L

internal fun endChildren(grace: Long = CHILD_GRACE_MS) {
    val until = System.currentTimeMillis() + grace
    while (System.currentTimeMillis() < until && ProcessHandle.current().descendants().anyMatch { it.isAlive }) Thread.sleep(100)
    ProcessHandle.current().descendants().filter { it.isAlive }.forEach { p ->
        println("kumapie: ending ${p.info().command().orElse("?").substringAfterLast('\\')} (pid ${p.pid()}) left at exit")
        p.destroyForcibly()
    }
}

private fun androidx.compose.ui.window.ApplicationScope.quit() {
    Thread({ Thread.sleep(3000); println("kumapie: exit still running after 3 s, forcing it"); kotlin.system.exitProcess(0) }, "quit-watchdog").apply { isDaemon = true }.start()
    exitApplication()
}

@Composable
private fun androidx.compose.ui.window.ApplicationScope.KumapieWindow(shown: Boolean) {
    var open by remember { mutableStateOf(shown || !Background.on) }
    androidx.compose.runtime.LaunchedEffect(Single.asked) { if (Single.asked > 0) open = true }
    val state = rememberWindowState(size = firstSize())
    if (Background.on) Tray(TrayIcon, tooltip = tr("kumapie: syncing"), onAction = { open = true }) {
        Item(tr("Open kumapie")) { open = true }
        Item(tr("Quit")) { quit() }
    }
    if (!open) return
    Window(onCloseRequest = {
        println("kumapie: close request, background=${Background.on}")
        if (Background.on) { if (fullScreen) toggleFullscreen(); open = false } else quit()
    }, title = "kumapie", state = state, onPreviewKeyEvent = { e ->
        HdPrep.covering || keys?.invoke(e) == true || e.type == KeyEventType.KeyDown && when {
            e.key == Key.F11 -> { toggleFullscreen(); true }
            e.key == Key.Escape && fullScreen -> { toggleFullscreen(); true }
            else -> false
        }
    }) {
        toggleFullscreen = { fullScreen = !fullScreen; borderless(window, fullScreen) }
        androidx.compose.runtime.LaunchedEffect(Single.asked) {
            if (Single.asked > 0) { window.extendedState = window.extendedState and java.awt.Frame.ICONIFIED.inv(); window.toFront(); window.requestFocus() }
        }
        Box(Modifier.fillMaxSize()) {
            App()
            HdPrepCover()
        }
    }
}

private const val DESIGN_W = 1600f
private const val DESIGN_H = 900f
private const val FIT_H = 820f
private const val SHRINK_BELOW = 0.95f
private const val SHRINK_MIN = 0.6f
private const val SCREEN_SHARE = 0.94f

internal fun fitted(screenW: Float, screenH: Float) = androidx.compose.ui.unit.DpSize(
    minOf(DESIGN_W, screenW * SCREEN_SHARE).dp, minOf(DESIGN_H, screenH * SCREEN_SHARE).dp)

private fun firstSize(): androidx.compose.ui.unit.DpSize = runCatching {
    val r = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    fitted(r.width.toFloat(), r.height.toFloat())
}.getOrDefault(androidx.compose.ui.unit.DpSize(DESIGN_W.dp, DESIGN_H.dp))

internal fun uiScale(w: Float, h: Float): Float {
    val small = minOf(w / DESIGN_W, h / FIT_H)
    return if (small < SHRINK_BELOW) small.coerceAtLeast(SHRINK_MIN) else (w / DESIGN_W).coerceIn(1f, 1.6f)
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
    data class Linked(val anilistId: Int) : Screen
    data class StreamTitle(val title: Found, val from: Tab) : Screen
    data class Stream(val pick: StreamPick, val from: Screen) : Screen
}

@Composable
internal fun App(first: Screen = Screen.Tabbed(Tab.HOME)) {
    val context = remember { android.content.Context() }
    val settings = remember { Settings(context).also { Jimaku.cache = context.cacheDir; if (listOf(Settings.TORRENTS, "addons", "rd_token").none(it.prefs::contains)) { it.addons = listOf(Addons.KITSU); it.streamTorrents(true) } } }
    LaunchedEffect(Unit) { PcShare.store.sweep(settings.prefs); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { io.github.pedrubik2000.kumapie.torrent.TorrentEngine.sweep(context.cacheDir) } }
    val urls = settings.addons
    val addons = remember(urls) { Addons(urls, settings.prefs) }
    var streams by remember { mutableStateOf<List<Pair<Show, Episode>>>(emptyList()) }
    var saved by remember { mutableStateOf<List<Found>>(emptyList()) }
    var playedAt by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var mines by remember { mutableStateOf<List<Mine>>(emptyList()) }
    var screen by remember { mutableStateOf(first) }
    var hidden by remember { mutableStateOf(ContinueHidden.read(settings.prefs)) }
    LaunchedEffect(PcSync.taken) { hidden = ContinueHidden.read(settings.prefs) }
    LaunchedEffect(Setup.open, settings.anilist) { if (!Setup.open) anilistLists(settings) { mines = it } }
    LaunchedEffect(Setup.goto) { if (Setup.goto != null) screen = Screen.Tabbed(Tab.SETTINGS) }
    LaunchedEffect(AnimeLink.asked) { AnimeLink.asked?.let { AnimeLink.asked = null; screen = Screen.Linked(it) } }
    LaunchedEffect(Unit) { LocalFiles.refresh(settings) }
    LaunchedEffect(Unit) { PcUpdate.check(settings.prefs) }
    val playing = screen is Screen.Stream
    LaunchedEffect(Unit) { io.github.pedrubik2000.kumapie.player.JimakuFix.changed = PcShare::redoSubs; PcShare.prepareSubs() }
    DisposableEffect(playing) {
        if (playing) io.github.pedrubik2000.kumapie.data.Playing.on = true
        onDispose { if (playing) io.github.pedrubik2000.kumapie.data.Playing.on = false }
    }
    LaunchedEffect(playing, addons, PcSync.taken) {
        if (playing) return@LaunchedEffect
        while (io.github.pedrubik2000.kumapie.data.Pending.busy) kotlinx.coroutines.delay(50)
        dueNow = withContext(Dispatchers.IO) { runCatching { Store.own.due().size }.getOrDefault(0) }
        saved = runCatching { addons.saved() }.getOrDefault(saved)
        playedAt = runCatching { addons.playedAt() }.getOrDefault(playedAt)
        goingThatExist(addons, context, settings) { streams = it }
    }
    fun open(f: Found, from: Tab) { screen = Screen.StreamTitle(f, from) }
    fun play(s: Show, e: Episode) { screen = Screen.Stream(StreamPick(s.found(), e.id, pickName(s.title, e.number)), screen) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
    val base = androidx.compose.ui.platform.LocalDensity.current
    val scale = uiScale(maxWidth.value, maxHeight.value)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density * scale, base.fontScale)) {
    Box(Modifier.fillMaxSize()) {
        val s = screen
        if (Setup.open) SetupScreen(settings)
        else if (s is Screen.Stream) StreamPlayer(addons, settings, s.pick, onClose = { screen = s.from }, onOpen = { open(it, (s.from as? Screen.Tabbed)?.tab ?: (s.from as? Screen.StreamTitle)?.from ?: Tab.HOME) }, onPlay = { screen = Screen.Stream(it, s.from) })
        else Row(Modifier.fillMaxSize()) {
            val tab = when (s) { is Screen.Tabbed -> s.tab; is Screen.StreamTitle -> s.from; else -> null }
            Rail(tab) { screen = Screen.Tabbed(it) }
            Box(Modifier.weight(1f).fillMaxSize()) {
                when (s) {
                    is Screen.Tabbed -> when (s.tab) {
                        Tab.HOME -> Home(addons, streams, mines, hidden, { hidden = it }, settings, openFound = { open(it, Tab.HOME) }, play = ::play, playFound = { f, n -> screen = Screen.Stream(StreamPick(f, "${f.id}:$n", pickName(f.name, n)), screen) })
                        Tab.LIBRARY -> Library(settings, mines, (saved + LocalFiles.founds).distinctBy { it.id }, playedAt) { open(it, Tab.LIBRARY) }
                        Tab.DISCOVER -> DiscoverScreen(addons, settings, mines) { open(it, Tab.DISCOVER) }
                        Tab.REVIEW -> ReviewScreen()
                        Tab.STATS -> StatsScreen()
                        Tab.SETTINGS -> SettingsScreen(remember { Setup.goto.also { Setup.goto = null } } ?: SECTIONS.first().first)
                    }
                    is Screen.Linked -> LinkedAnime(settings, s.anilistId, onFound = { open(it, Tab.HOME) }) { screen = Screen.Tabbed(Tab.HOME) }
                    is Screen.StreamTitle -> StreamTitlePage(addons, settings, s.title, onBack = { screen = Screen.Tabbed(s.from) }) { screen = Screen.Stream(it, s) }
                    else -> Unit
                }
                UpdateBanner(Modifier.align(Alignment.BottomEnd))
            }
        }
    }
    }
    }
}
