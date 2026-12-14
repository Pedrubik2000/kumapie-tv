package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Word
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

private const val HOVER_REST_MS = 250L

@Composable
internal fun ScenePlayer(settings: Settings, episode: EpisodeDetail, label: String, onNext: (() -> Unit)?, onClose: () -> Unit, backend: StreamBackend, last: Boolean, onOpen: (Found) -> Unit, titleId: String? = null, fit: PcFit? = null) {
    val scope = rememberCoroutineScope()
    val player = remember { VlcPlayer() }
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    var resumeAfter by remember { mutableStateOf(false) }
    val ctl = remember {
        SceneController(PcDicts.yomitan.personal.join(episode), player, settings, backend).apply {
            if (!settings.prefs.contains("subtitles")) subtitles = io.github.pedrubik2000.kumapie.data.Subtitles.TARGET
        }
    }
    var vlcEnglish by remember { mutableStateOf(ctl.scenes.all { it.english.isEmpty() }) }
    val sticky = vlcEnglish && ctl.showEnglish
    LaunchedEffect(focused, sticky) { if (player.showSubs != sticky) player.showSubs = sticky }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(started) { if (started && vlcEnglish) EmbeddedEnglish.follow(episode.video, ctl) { vlcEnglish = false } }
    var menu by remember { mutableStateOf(false) }
    val picker = remember { WordPicker(ctl, backend, scope).apply { looked = { w -> val e = loggedWord(ctl, line, w); scope.launch(Dispatchers.IO) { runCatching { wordLog().look(e) } } } } }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    var hover by remember { mutableStateOf<Rect?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var entry by remember { mutableStateOf<PcLookup.Entry?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    var moved by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    var volume by remember { mutableIntStateOf(100) }
    var failed by remember { mutableStateOf(false) }
    val chrome = !ctl.playing || now - moved < 2_500

    fun close() { picker.close(); if (resumeAfter && !ctl.playing) ctl.togglePlay(); resumeAfter = false }
    var hdCue by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var hdScene by remember { mutableStateOf<io.github.pedrubik2000.kumapie.data.Scene?>(null) }
    var area by remember { mutableStateOf(Rect.Zero) }
    var subTop by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(area.size) { if (Hd.showing) { resumeAfter = false; Hd.pc.hidePopup() } }
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    fun tap(line: Int, seg: Int) { if (!picker.isOpen) resumeAfter = ctl.playing; picker.tap(line, seg) }
    fun hdOpen(line: Int, seg: Int, char: Int, left: Float, top: Float): Boolean {
        val segments = ctl.scene.cues.getOrNull(line)?.segments?.map { it.text } ?: return false
        Hd.pc.setViewport((area.width / density).toInt(), (area.height / density).toInt())
        val y = subTop?.let { t -> place[0]?.takeIf { it.isAttached }?.let { minOf(top, t - it.positionInRoot().y) } } ?: top
        if (!Hd.show(segments, seg, char, left.toInt(), y.toInt())) return false
        picker.close()
        hdCue = ctl.scene.cues.getOrNull(line)?.let { (it.start * 1000).toLong() to (it.end * 1000).toLong() }
        hdScene = ctl.scene
        if (ctl.playing) { resumeAfter = true; ctl.togglePlay() }
        return true
    }
    fun hdTap(t: SubtitleTap.Word): Boolean {
        val r = t.onScreen ?: return false
        val screen = place[0]?.takeIf { it.isAttached }?.localToScreen(Offset.Zero) ?: return false
        return hdOpen(t.line, t.seg, t.char, r.left - screen.x, r.top - screen.y)
    }
    var hovered by remember { mutableStateOf<Pair<SubtitleTap.Word, (Int, Int) -> Rect?>?>(null) }
    LaunchedEffect(ctl.index) { hovered = null }
    LaunchedEffect(hovered) {
        val (w, span) = hovered ?: return@LaunchedEffect run { hover = null }
        val segments = ctl.scene.cues.getOrNull(w.line)?.segments?.map { it.text } ?: return@LaunchedEffect run { hover = null }
        if (Hd.on && Hd.ready) delay(40)
        hover = if (Hd.on && Hd.ready) withContext(Dispatchers.IO) { Hd.matchLength(segments, w.seg, w.char) }?.let { span(w.char, it) }
            else if (ctl.plainWords) null else span(0, segments.getOrNull(w.seg)?.length ?: 0)
    }
    LaunchedEffect(hovered, Hd.scanHeld && !Hd.hoverMode()) {
        val (w, span) = hovered ?: return@LaunchedEffect
        fun blocked() = !Hd.on || picker.isOpen || menu || !Hd.scans()
        if (blocked()) return@LaunchedEffect
        kotlinx.coroutines.delay(maxOf(Hd.scanDelayMs(), if (Hd.scanHeld) 0L else HOVER_REST_MS))
        if (blocked()) return@LaunchedEffect
        val root = place[0]?.takeIf { it.isAttached }?.positionInRoot() ?: return@LaunchedEffect
        val r = span(w.char, 1) ?: return@LaunchedEffect
        hdOpen(w.line, w.seg, w.char, r.left - root.x, r.top - root.y)
    }
    fun word(): String? = picker.selected?.word
    fun mine() {
        if (!picker.isOpen || !picker.cardOpen) return
        val key = word() ?: return
        val w = ctl.words[key]
        if (!CardsTo.anki && w?.card != null && w.card != "u") { status = tr("Already in your reviews"); return }
        CardRemoval.clear()
        val scene = ctl.scene
        val line = picker.line
        val logged = loggedWord(ctl, line, key)
        val surface = picker.selected?.text.orEmpty()
        val look = entry
        val plain = scene.def(line, key)?.english?.takeIf { it.isNotBlank() } ?: (scene.meanings[key] ?: w?.meaning).orEmpty()
        val cue = scene.cues.getOrNull(line) ?: scene.cues.firstOrNull()
        val shot = java.io.File.createTempFile("kumapie-shot", ".jpg").takeIf { player.snapshot(it, 640) }
        status = tr("Adding…")
        scope.launch {
            runCatching { withContext(Dispatchers.IO) {
                val audio = cue?.let { c -> PcCut.line(episode.video, (c.start * 1000).toLong(), (c.end * 1000).toLong()) }
                val card = look?.let { PcLookup.card(it, surface, cue?.text.orEmpty()) }
                val id = Store.mine(episode, scene, line, key, surface, w?.reading.orEmpty(), card?.first ?: io.github.pedrubik2000.kumapie.lang.MinedCard.esc(plain), audio, shot, card?.second)
                runCatching { wordLog().add(logged) }
                id
            } }
                .onSuccess { id -> ctl.words[key]?.let { CardRemoval.before(Store.cardWords(key, it.reading), it.card); ctl.words[key] = it.copy(card = "b") }; CardRemoval.mined(id); status = if (CardsTo.anki) tr("Sent to Anki · %s", CardsTo.deck) else tr("Added to your reviews") }
                .onFailure { status = if (it is Store.AlreadyThere) it.message else tr("Couldn't add: %s", it.message) }
        }
    }
    fun endEdit(changed: Boolean) {
        editing = null
        if (changed) {
            val joined = PcDicts.yomitan.personal.joinScenes(ctl.lang.code, ctl.scenes)
            ctl.rejoin(joined, io.github.pedrubik2000.kumapie.lang.PersonalDictionary.newKeys(joined, ctl.words.keys))
            PcSync.syncNow()
        }
        if (resumeAfter && !ctl.playing) ctl.togglePlay()
        resumeAfter = false
    }
    fun setVolume(v: Int) { volume = v.coerceIn(0, 150); player.volume = volume }
    var note by remember { mutableStateOf<String?>(null) }
    var noteAt by remember { mutableLongStateOf(0L) }
    var timing by remember { mutableStateOf(io.github.pedrubik2000.kumapie.lang.FitKeys.kept(settings.prefs, episode.id)) }
    var noteMs by remember { mutableLongStateOf(1_800L) }
    fun say(s: String, ms: Long = 1_800L) { note = s; noteMs = ms; noteAt = android.os.SystemClock.uptimeMillis() }
    fun nudge(by: Double) {
        io.github.pedrubik2000.kumapie.lang.FitKeys.shift(ctl, settings.prefs, by)
        timing = io.github.pedrubik2000.kumapie.lang.FitKeys.kept(settings.prefs, episode.id)
        say(tr("Subtitles %s %.1f s · timing %s").format(java.util.Locale.ROOT, if (by < 0) tr("earlier") else tr("later"), kotlin.math.abs(by), offsetText(timing)))
    }
    fun resetTiming() {
        io.github.pedrubik2000.kumapie.lang.FitKeys.reset(ctl, settings.prefs)
        timing = 0.0
        say(tr("Subtitle timing reset"))
    }
    fun togglePause() {
        ctl.togglePauseAtSceneEnd()
        say(if (ctl.pauseAtSceneEnd) tr("Pause after each line: on") else tr("Pause after each line: off"))
    }
    fun togglePrimed() {
        ctl.togglePauseAtSceneStart()
        say(if (ctl.pauseAtSceneStart) tr("Pause before line: on") else tr("Pause before line: off"))
    }
    fun report() {
        val env = io.github.pedrubik2000.kumapie.lang.CrashEnv("pc", System.getProperty("os.name").orEmpty(), System.getProperty("os.version").orEmpty(), System.getProperty("os.arch").orEmpty(),
            "desktop", System.getProperty("jpackage.app-version") ?: "dev")
        browse(io.github.pedrubik2000.kumapie.lang.SubReports.send(io.github.pedrubik2000.kumapie.lang.SubReports.of(ctl, settings.prefs), env).issue)
        say(tr("Opened a ready-filled report in your browser"))
    }
    fun slow() { ctl.toggleSlow(); say(if (ctl.slow) tr("Speed 0.75×") else tr("Speed 1×")) }
    fun mode(m: io.github.pedrubik2000.kumapie.data.Subtitles) { ctl.changeSubtitles(m); say(tr("Subtitles: ") + tr(MENU_MODES.first { it.first == m }.second)) }
    fun replay() { Hd.pc.hidePopup(); close(); ctl.replayLine(); if (!ctl.playing) ctl.togglePlay() }
    fun skip(s: io.github.pedrubik2000.kumapie.player.Song) { ctl.seekTo(s.end); say(if (s.ending) tr("Ending skipped") else tr("Intro skipped")) }
    val actions = MenuActions(::togglePause, ::togglePrimed, ::nudge, ::resetTiming, ::slow, ::mode, { player.setAudio(it) }, ::replay, ::report, ::skip)

    LaunchedEffect(Unit) {
        player.open(episode.video)
        if (kotlinx.coroutines.withTimeoutOrNull(15_000) { while (!player.seekable) delay(50) } == null) { failed = true; backend.opened(false, 0); return@LaunchedEffect }
        backend.opened(true, player.duration)
        player.volume = volume
        player.loadAudio(pickJapanese = true)
        if (player.showSubs) player.showSubs = true
        if (ctl.slow) player.setPlaybackSpeed(0.75f)
        ctl.begin(paused = System.getProperty("kumapie.shot") != null)
        started = true
    }
    LaunchedEffect(Hd.showing) { if (!Hd.showing && resumeAfter && !picker.isOpen) { resumeAfter = false; if (!ctl.playing) ctl.togglePlay() } }
    LaunchedEffect(Unit) { while (true) { ctl.tick(); fit?.landed(ctl); now = android.os.SystemClock.uptimeMillis(); delay(40) } }
    LaunchedEffect(picker.line, picker.seg, picker.isOpen) { status = null }
    LaunchedEffect(CardRemoval.minedAt) { if (System.currentTimeMillis() - CardRemoval.minedAt < 1_000) say(tr("Added · U to undo"), CardRemoval.UNDO_MS) }
    LaunchedEffect(CardRemoval.changed) {
        val gone = CardRemoval.take()
        ctl.words.toList().forEach { (k, w) ->
            val forms = Store.cardWords(k, w.reading)
            if (w.card != null && w.card != "u" && forms.any { it in gone } && forms.none { Store.srs.cardId(it) != null }) ctl.words[k] = w.copy(card = CardRemoval.priorCard(forms))
        }
    }
    LaunchedEffect(picker.line, picker.seg, picker.cardOpen) {
        entry = null
        if (picker.cardOpen && picker.selected?.word != null) entry = withContext(Dispatchers.Default) { PcLookup.look(ctl, picker.line, picker.seg) }
    }
    DisposableEffect(Unit) {
        Hd.pc.scenePicture = {
            val f = java.io.File.createTempFile("kumapie-hd", ".jpg")
            var ok = false
            try { javax.swing.SwingUtilities.invokeAndWait { ok = player.snapshot(f, 640) }; if (ok) f.readBytes() else null } finally { f.delete() }
        }
        Hd.scene = { hdScene?.let { io.github.pedrubik2000.kumapie.lang.MinedCard.context("Mined", episode.show, episode.title, it.ms) to io.github.pedrubik2000.kumapie.lang.MinedCard.tags(episode.show, io.github.pedrubik2000.kumapie.data.Lang.JAPANESE, true) } }
        Hd.pc.sceneAudio = {
            hdCue?.let { (start, end) -> PcCut.line(episode.video, start, end, opus = true) }?.let { f -> try { f.readBytes() } finally { f.delete() } }
        }
        keys = handler@{ e ->
            if (e.key == Key.Tab) {
                val held = vlcEnglish && (e.type == KeyEventType.KeyDown || ctl.showEnglish)
                if (player.showSubs != held) player.showSubs = held
                return@handler true
            }
            if (editing != null) return@handler (e.type == KeyEventType.KeyDown && e.key == Key.Escape).also { if (it) endEdit(false) }
            if (e.type != KeyEventType.KeyDown) return@handler false
            if (e.key == Key.U && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && CardRemoval.canUndo()) {
                Hd.pc.hidePopup()
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { CardRemoval.undo() } }
                        .onSuccess { say(if (it) tr("Card removed") else tr("Couldn't remove the card")) }
                        .onFailure { say(tr("Couldn't remove the card: %s", it.message ?: "$it")) }
                }
                return@handler true
            }
            if (HdImage.over && Hd.showing && e.key != Key.Escape) return@handler false
            when (e.key) {
                Key.Spacebar -> if (Hd.showing) Hd.pc.hidePopup() else if (picker.isOpen) close() else ctl.togglePlay()
                Key.DirectionRight -> { Hd.pc.hidePopup(); picker.close(); ctl.step(true) }
                Key.DirectionLeft -> { Hd.pc.hidePopup(); picker.close(); ctl.step(false) }
                Key.DirectionUp -> setVolume(volume + 10)
                Key.DirectionDown -> setVolume(volume - 10)
                Key.F -> toggleFullscreen()
                Key.M -> if (picker.isOpen && picker.cardOpen) mine() else { Hd.pc.hidePopup(); menu = !menu }
                Key.P -> togglePause()
                Key.S -> slow()
                Key.V -> mode(nextMode(ctl.subtitles))
                Key.R -> replay()
                Key.I -> nextSong(ctl.songs, ctl.position)?.let(::skip) ?: return@handler false
                Key.Z -> if (e.isCtrlPressed) return@handler false else nudge(if (e.isShiftPressed) -1.0 else -0.1)
                Key.X -> if (e.isCtrlPressed) return@handler false else nudge(if (e.isShiftPressed) 1.0 else 0.1)
                Key.Escape -> if (menu) menu = false else if (Hd.showing) Hd.pc.hidePopup() else if (picker.isOpen) close() else if (fullScreen) toggleFullscreen() else onClose()
                else -> return@handler false
            }
            moved = android.os.SystemClock.uptimeMillis()
            true
        }
        onDispose {
            Hd.pc.hidePopup()
            Hd.pc.scenePicture = null
            Hd.pc.sceneAudio = null
            Hd.scene = null
            keys = null
            ctl.tick()
            ctl.report()
            backend.leave(ctl.position, player.duration)
            picker.release()
            player.release()
            fit?.close()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    Box(Modifier.fillMaxSize().onGloballyPositioned { area = it.boundsInRoot(); place[0] = it }.onPointerEvent(PointerEventType.Move) { moved = android.os.SystemClock.uptimeMillis() }) {
        VideoFrame(player, Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onTap = { if (menu) menu = false else if (Hd.showing) Hd.pc.hidePopup() else if (picker.isOpen) close() else ctl.togglePlay() }, onDoubleTap = { toggleFullscreen() })
        })
        if (chrome || picker.isOpen) TopBar(ctl, label, onClose)
        Japanese.status?.let { Line(it, Look.mono, Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) }
        note?.takeIf { now - noteAt < noteMs }?.let { Line(it, Look.mono.copy(color = Look.ink), Modifier.align(Alignment.TopCenter).padding(top = 96.dp).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 14.dp, vertical = 8.dp)) }
        if (failed) Column(Modifier.align(Alignment.Center).background(Color.Black).padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Caps(tr("Can't open the video"), color = Look.ink, size = 16.sp)
            Button(tr("Back"), primary = true, onClick = onClose)
        }
        Subtitles(ctl, picker, onAnchor = { anchor = it }, onTap = { t ->
            when (t) {
                is SubtitleTap.Word -> if (!hdTap(t)) tap(t.line, t.seg)
                SubtitleTap.Box -> if (Hd.showing) Hd.pc.hidePopup() else if (picker.isOpen) close() else ctl.togglePlay()
            }
        }, onHover = { w, span -> hovered = if (w != null && span != null) w to span else null }, onBoxTop = { subTop = it }, lift = englishLift(player, area, density, settings.subtitleStyle.position))
        hover?.takeIf { !picker.isOpen }?.let { r ->
            Box(Modifier.offset { IntOffset(r.left.toInt(), (r.bottom + 2.dp.toPx()).toInt()) }
                .width(with(androidx.compose.ui.platform.LocalDensity.current) { r.width.toDp() }).height(2.dp).background(Look.ink))
        }
        val key = word()
        if (picker.isOpen && picker.cardOpen && key != null) anchor?.let { a ->
            MeaningCard(ctl, picker, a, maxWidth = 560.dp, ownMeaning = false, onClose = ::close,
                container = Modifier.background(Color.Black).drawBehind {
                    drawRect(Look.accent, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
                },
                footer = { LookupBody(entry, picker.selected?.text.orEmpty(), ctl.words[key] ?: Word("u", "")); CardFooter(ctl, picker, key, status, onMine = ::mine) { editing = picker.selected?.text; picker.close() } })
        }
        editing?.let { PersonalEditor(it, ::endEdit) }
        if (Hd.on && Hd.ready) HdImageOverlay(density)
        val target = ctl.skipTarget()
        if (target != null && !picker.isOpen && !menu) ctl.songs.firstOrNull { it.end == target }?.let { s ->
            Button(if (s.ending) tr("Skip ending") else tr("Skip intro"), Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp), primary = true) { skip(s) }
        }
        if ((chrome || menu) && !picker.isOpen) BottomBar(ctl, player, volume, ::setVolume, menu, { Hd.pc.hidePopup(); menu = !menu }, Modifier.align(Alignment.BottomCenter))
        if (menu && !picker.isOpen) PlayerMenu(ctl, player, timing, actions, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 72.dp))
        if (last && ctl.index == ctl.scenes.lastIndex && ctl.atSceneEnd && !picker.isOpen) {
            FinishScreen(settings, titleId, tr("%s finished", label.ifEmpty { tr("Episode") }), onNext, onClose, onOpen, Modifier.pointerInput(Unit) { detectTapGestures { } })
        }
        if (!last && onNext != null && ctl.index == ctl.scenes.lastIndex && ctl.atSceneEnd && !picker.isOpen) LaunchedEffect(Unit) { onNext() }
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
        Line(tr("Line %1\$d / %2\$d", ctl.index + 1, ctl.scenes.size), Look.mono.copy(color = Look.ink))
    }
}

internal fun offsetText(s: Double): String = "%+.1f s".format(java.util.Locale.ROOT, if (kotlin.math.abs(s) < 0.05) 0.0 else s)

@Composable
private fun BottomBar(ctl: SceneController, player: VlcPlayer, volume: Int, setVolume: (Int) -> Unit, menu: Boolean, toggleMenu: () -> Unit, modifier: Modifier) {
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
        Line(tr("← → line"), Look.mono)
        Line("🔈", Look.body, Modifier.clicks { setVolume(if (volume > 0) 0 else 100) })
        Box(Modifier.width(70.dp).height(16.dp).pointerInput(Unit) {
            detectTapGestures { p -> setVolume((150 * p.x / size.width).toInt()) }
        }, contentAlignment = Alignment.Center) { Progress(volume / 150f, Modifier.fillMaxWidth()) }
        Line("⛶", Look.body.copy(fontSize = 16.sp), Modifier.clicks { toggleFullscreen() })
        Line("⚙", Look.body.copy(fontSize = 16.sp, color = if (menu) Color.Black else Look.ink),
            Modifier.background(if (menu) Look.accent else Color.Transparent).clicks(toggleMenu).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun ColumnScope.CardFooter(ctl: SceneController, picker: WordPicker, key: String, status: String?, onMine: () -> Unit, onMeaning: () -> Unit) {
    val w = ctl.words[key] ?: Word("u", "")
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(if (w.marked) tr("Not known") else tr("Known")) { picker.toggleKnown() }
        Button(tr("My meaning"), onClick = onMeaning)
        Button(if (CardsTo.anki) tr("Add to Anki") else tr("Add to reviews"), primary = true, onClick = onMine)
        Spacer(Modifier.width(10.dp))
        Line(tr("M add · Esc close"), Look.mono)
    }
    status?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp)) }
}


private fun englishLift(player: VlcPlayer, area: Rect, density: Float, position: Int): androidx.compose.ui.unit.Dp {
    if (!player.englishOn) return 0.dp
    val img = player.frame ?: return 0.dp
    return englishLift(area.width, area.height, img.width, img.height, density, position)
}

internal fun englishLift(w: Float, h: Float, videoW: Int, videoH: Int, density: Float, position: Int): androidx.compose.ui.unit.Dp {
    if (w <= 0f || h <= 0f || videoW <= 0 || videoH <= 0) return 0.dp
    val video = minOf(w / videoW, h / videoH) * videoH
    val english = (h - video) / 2 + video * 0.22f
    val chosen = h * io.github.pedrubik2000.kumapie.data.SubtitleStyle.LIFT[position]
    return (maxOf(english / density - 40f, chosen / density)).coerceAtLeast(0f).dp
}
