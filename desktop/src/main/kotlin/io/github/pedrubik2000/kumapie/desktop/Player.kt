package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import io.github.pedrubik2000.kumapie.ui.MeaningCard
import io.github.pedrubik2000.kumapie.ui.SubtitleTap
import io.github.pedrubik2000.kumapie.ui.Subtitles
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.wordColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
fun PlayerScreen(api: Api, settings: Settings, show: Show, episode: Episode, onNext: (Episode) -> Unit, onClose: () -> Unit) {
    var detail by remember(episode.id) { mutableStateOf<EpisodeDetail?>(null) }
    var error by remember(episode.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(episode.id) {
        runCatching { api.episode(episode.id).let { withContext(Dispatchers.IO) { Store.local(it.copy(show = show.shown), episode.resume ?: it.resume) } } }.onSuccess { detail = it }.onFailure { error = it.message ?: "$it" }
    }
    DisposableEffect(episode.id) {
        keys = { e -> if (detail == null && e.type == KeyEventType.KeyDown && e.key == Key.Escape) { if (fullScreen) toggleFullscreen() else onClose(); true } else false }
        onDispose { keys = null }
    }
    val next = show.episodes.getOrNull(show.episodes.indexOfFirst { it.id == episode.id } + 1)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Caps("Can't open ${episode.title}", color = Look.ink, size = 16.sp)
                Line(error!!, Look.body.copy(color = Look.muted), Modifier.padding(top = 10.dp, bottom = 18.dp))
                Button("Back", primary = true, onClick = onClose)
            }
            detail == null -> Caps("${show.shown} · ${episode.title}", Modifier.align(Alignment.Center))
            else -> androidx.compose.runtime.key(episode.id) { ScenePlayer(api, settings, detail!!, episode.title, next?.let { { onNext(it) } }, onClose, ownProgress = true) }
        }
    }
}

@Composable
internal fun ScenePlayer(api: Api, settings: Settings, episode: EpisodeDetail, label: String, onNext: (() -> Unit)?, onClose: () -> Unit, ownProgress: Boolean) {
    val scope = rememberCoroutineScope()
    val player = remember { VlcPlayer() }
    var resumeAfter by remember { mutableStateOf(false) }
    val backend = remember { PcBackend(api, ownProgress) }
    val ctl = remember { SceneController(episode, player, settings, backend) }
    val picker = remember { WordPicker(ctl, backend, scope) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    var hover by remember { mutableStateOf<Rect?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var moved by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    var volume by remember { mutableIntStateOf(100) }
    var failed by remember { mutableStateOf(false) }
    val chrome = !ctl.playing || now - moved < 2_500

    fun close() { picker.close(); if (resumeAfter && !ctl.playing) ctl.togglePlay(); resumeAfter = false }
    fun tap(line: Int, seg: Int) { if (!picker.isOpen) resumeAfter = ctl.playing; picker.tap(line, seg) }
    fun word(): String? = picker.selected?.word
    fun mine() {
        if (!picker.isOpen || !picker.cardOpen) return
        val key = word() ?: return
        val w = ctl.words[key]
        if (w?.card != null && w.card != "u") { status = "Already in your reviews"; return }
        val scene = ctl.scene
        val line = picker.line
        val surface = picker.selected?.text.orEmpty()
        val meaning = scene.def(line, key)?.english?.takeIf { it.isNotBlank() } ?: (scene.meanings[key] ?: w?.meaning).orEmpty()
        val cue = scene.cues.getOrNull(line) ?: scene.cues.firstOrNull()
        val shot = java.io.File.createTempFile("kumapie-shot", ".jpg").takeIf { player.snapshot(it, 640) }
        status = "Adding…"
        scope.launch {
            runCatching { withContext(Dispatchers.IO) {
                val audio = cue?.let { c -> cutLine(api.url(episode.video), (c.start * 1000).toLong(), (c.end * 1000).toLong()) }
                Store.mine(episode, scene, line, key, surface, w?.reading.orEmpty(), meaning, audio, shot)
            } }
                .onSuccess { ctl.words[key]?.let { ctl.words[key] = it.copy(card = "b") }; status = "Added to your reviews" }
                .onFailure { status = if (it is Store.AlreadyThere) it.message else "Couldn't add: ${it.message}" }
        }
    }
    fun setVolume(v: Int) { volume = v.coerceIn(0, 150); player.volume = volume }

    LaunchedEffect(Unit) {
        player.open(api.url(episode.video))
        if (kotlinx.coroutines.withTimeoutOrNull(15_000) { while (!player.seekable) delay(50) } == null) { failed = true; return@LaunchedEffect }
        player.volume = volume
        ctl.begin(paused = System.getProperty("kumapie.shot") != null)
    }
    LaunchedEffect(Unit) { while (true) { ctl.tick(); now = android.os.SystemClock.uptimeMillis(); delay(40) } }
    LaunchedEffect(picker.line, picker.seg, picker.isOpen) { status = null }
    DisposableEffect(Unit) {
        keys = handler@{ e ->
            if (e.type != KeyEventType.KeyDown) return@handler false
            when (e.key) {
                Key.Spacebar -> if (picker.isOpen) close() else ctl.togglePlay()
                Key.DirectionRight -> { picker.close(); ctl.step(true) }
                Key.DirectionLeft -> { picker.close(); ctl.step(false) }
                Key.DirectionUp -> setVolume(volume + 10)
                Key.DirectionDown -> setVolume(volume - 10)
                Key.F -> toggleFullscreen()
                Key.M -> mine()
                Key.Escape -> if (picker.isOpen) close() else if (fullScreen) toggleFullscreen() else onClose()
                else -> return@handler false
            }
            moved = android.os.SystemClock.uptimeMillis()
            true
        }
        onDispose {
            keys = null
            ctl.tick()
            ctl.report()
            picker.release()
            player.release()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Move) { moved = android.os.SystemClock.uptimeMillis() }) {
        VideoFrame(player, Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onTap = { if (picker.isOpen) close() else ctl.togglePlay() }, onDoubleTap = { toggleFullscreen() })
        })
        if (chrome || picker.isOpen) TopBar(ctl, label, onClose)
        if (failed) Column(Modifier.align(Alignment.Center).background(Color.Black).padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Caps("Can't open the video", color = Look.ink, size = 16.sp)
            Button("Back", primary = true, onClick = onClose)
        }
        Subtitles(ctl, picker, onAnchor = { anchor = it }, onTap = { t ->
            when (t) {
                is SubtitleTap.Word -> tap(t.line, t.seg)
                SubtitleTap.Box -> if (picker.isOpen) close() else ctl.togglePlay()
            }
        }, onHover = { _, r -> hover = r })
        hover?.takeIf { !picker.isOpen }?.let { r ->
            Box(Modifier.offset { IntOffset(r.left.toInt(), (r.bottom + 2.dp.toPx()).toInt()) }
                .width(with(androidx.compose.ui.platform.LocalDensity.current) { r.width.toDp() }).height(2.dp).background(Look.ink))
        }
        val key = word()
        if (picker.isOpen && picker.cardOpen && key != null) anchor?.let { a ->
            MeaningCard(ctl, picker, a, maxWidth = 560.dp, onTapDef = picker::tapInDef, onClose = ::close,
                container = Modifier.background(Color.Black).drawBehind {
                    drawRect(Look.accent, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
                },
                heading = Look.mincho(34.sp), footer = { CardFooter(ctl, picker, key, status, onMine = ::mine) })
        }
        if (chrome && !picker.isOpen) BottomBar(ctl, player, volume, ::setVolume, Modifier.align(Alignment.BottomCenter))
        if (ctl.index == ctl.scenes.lastIndex && ctl.atSceneEnd && !picker.isOpen && onNext != null) {
            Column(Modifier.align(Alignment.Center).background(Color.Black).padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Caps("Episode done", color = Look.ink, size = 16.sp)
                Button("Next episode", primary = true, icon = "▶", onClick = onNext)
            }
        }
    }
}

@Composable
private fun TopBar(ctl: SceneController, label: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
        .padding(start = 24.dp, end = 32.dp, top = 18.dp, bottom = 36.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.clicks(onClose).padding(horizontal = 8.dp, vertical = 4.dp)) { Line("←", Look.body.copy(fontSize = 18.sp)) }
        Line(ctl.episode.show, Look.mincho(18.sp))
        Line(label, Look.mono)
        Spacer(Modifier.weight(1f))
        Line("Line ${ctl.index + 1} / ${ctl.scenes.size}", Look.mono.copy(color = Look.ink))
    }
}

private fun clock(s: Double): String { val t = s.toInt().coerceAtLeast(0); return "%d:%02d".format(t / 60, t % 60) }

@Composable
private fun BottomBar(ctl: SceneController, player: VlcPlayer, volume: Int, setVolume: (Int) -> Unit, modifier: Modifier) {
    val total = player.duration / 1000.0
    val at = ctl.position
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
        .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Line(if (ctl.playing) "❚❚" else "▶", Look.body.copy(fontSize = 15.sp), Modifier.clicks { ctl.togglePlay() })
        Line("${clock(at)} / ${clock(total)}", Look.mono.copy(color = Look.ink))
        Box(Modifier.weight(1f).height(16.dp).pointerInput(total) {
            detectTapGestures { p -> if (total > 0) ctl.seekTo(total * p.x / size.width) }
        }, contentAlignment = Alignment.Center) {
            Progress(if (total > 0) (at / total).toFloat() else 0f, Modifier.fillMaxWidth())
        }
        Line("← → line", Look.mono)
        Line("🔈", Look.body, Modifier.clicks { setVolume(if (volume > 0) 0 else 100) })
        Box(Modifier.width(70.dp).height(16.dp).pointerInput(Unit) {
            detectTapGestures { p -> setVolume((150 * p.x / size.width).toInt()) }
        }, contentAlignment = Alignment.Center) { Progress(volume / 150f, Modifier.fillMaxWidth()) }
        Line("⛶", Look.body.copy(fontSize = 16.sp), Modifier.clicks { toggleFullscreen() })
    }
}

@Composable
private fun ColumnScope.CardFooter(ctl: SceneController, picker: WordPicker, key: String, status: String?, onMine: () -> Unit) {
    val w = ctl.words[key] ?: Word("u", "")
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(if (w.marked) "Not known" else "Known") { picker.toggleKnown() }
        Button("Add to reviews", primary = true, onClick = onMine)
        Spacer(Modifier.width(10.dp))
        Line("M add · Esc close", Look.mono)
    }
    status?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp)) }
}

private fun cutLine(src: String, startMs: Long, endMs: Long): java.io.File? = runCatching {
    val q = "src=${java.net.URLEncoder.encode(src, "UTF-8")}&start=$startMs&end=$endMs&lang=ja&kind=ogg"
    val c = java.net.URI("$SERVER/api/tv/cut?$q").toURL().openConnection().apply { connectTimeout = 5_000; readTimeout = 60_000 }
    java.io.File.createTempFile("kumapie-line", ".ogg").also { f -> c.getInputStream().use { i -> f.outputStream().use { i.copyTo(it) } } }
}.getOrNull()
