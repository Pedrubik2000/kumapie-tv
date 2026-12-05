package io.github.pedrubik2000.kumapie.mobile.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.MeaningCard
import io.github.pedrubik2000.kumapie.ui.SubtitleTap
import io.github.pedrubik2000.kumapie.ui.Subtitles
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import io.github.pedrubik2000.kumapie.i18n.tr

/** Loads the episode (from the PC, or its download), then plays it scene by scene, full screen in landscape. */
@Composable
fun PlayerScreen(library: Library, show: Show, episode: Episode, startAt: Double? = null, onBack: () -> Unit) {
    var upright by remember { mutableStateOf(library.settings.upright) }
    // Upright: the same player (one video for the episode), held upright, swipe left/right for the scenes.
    key(upright) { FullScreen(if (upright) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) }
    var detail by remember { mutableStateOf<EpisodeDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val scopeShift = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(attempt) {
        error = null
        runCatching { library.episode(episode.id).also { check(it.video.isNotBlank()) { tr("This episode's video isn't on this device any more, and there's no PC to play it from.") } } }
            .onSuccess { detail = if (startAt != null) it.copy(resume = startAt + 0.05) else it }.onFailure { error = it.message ?: it.toString() }
    }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val d = detail
        when {
            error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(error ?: "", color = Colors.text)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(shape = androidx.compose.ui.graphics.RectangleShape, onClick = { attempt++ }) { Text(tr("Try again")) }
                    TextButton(onClick = onBack) { Text(tr("Back")) }
                }
            }
            d == null -> Text("${show.title} · ${episode.title}", color = Colors.dim, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.Center))
            // By identity: key(d) hashed the whole episode (every scene, line and word) on each recomposition, ~15% of
            // the main thread while playing (Pixel 8a, simpleperf).
            else -> key(System.identityHashCode(d)) {
                ScenePlayer(library, library.settings, library.backend(d.lang), d, startPaused = startAt != null, onBack,
                    onUpright = { upright = !upright; library.settings.upright = upright }, uprightNow = upright,
                    // Subtitle timing (episodes made here): moves every line, then reloads the episode where it was.
                    onShift = if (!io.github.pedrubik2000.kumapie.mobile.local.LocalEpisodes.isLocal(d.id)) null else ({ secs, at ->
                        library.local.shift(d.id, secs)
                        io.github.pedrubik2000.kumapie.mobile.local.SyncWorker.now(context) // the new timing to the PC
                        detail = null
                        scopeShift.launch {
                            runCatching { library.episode(episode.id) }.onSuccess { detail = it.copy(resume = at) }
                        }
                    }))
            }
        }
    }
}

/** Landscape, no system bars, screen kept on, while the player is open. */
@Composable
private fun FullScreenLandscape() = FullScreen(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)

/** No system bars and the screen kept on, in [orientation] (landscape player, upright feed). */
@Composable
internal fun FullScreen(orientation: Int) {
    val activity = LocalContext.current as Activity
    val view = LocalView.current
    DisposableEffect(Unit) {
        activity.requestedOrientation = orientation
        val bars = WindowCompat.getInsetsController(activity.window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        // A sheet (⋮, feed levels) is its own window and brings the bars back; they stayed over the top bar after it.
        val refocus = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) bars.hide(WindowInsetsCompat.Type.systemBars()) }
        view.viewTreeObserver.addOnWindowFocusChangeListener(refocus)
        view.keepScreenOn = true
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(refocus)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
}

/**
 * Touch: tap the video = play/pause (at a scene end: next scene); swipe left/right = next/previous scene;
 * double-tap the left half = replay the line, the right half = replay the scene. Subtitles: a tap on them is a tap on
 * the video (the mode is set only in ⋮ › Subtitles, user 2026-10-11); blurred ones are readable while paused, and
 * a tap on a readable word opens its card. ⋮ = options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScenePlayer(
    library: Library,
    settings: Settings,
    backend: Backend,
    episode: EpisodeDetail,
    startPaused: Boolean,
    onBack: () -> Unit,
    /** Switches between landscape and upright (null: no switch, e.g. in the feed). */
    onUpright: (() -> Unit)? = null,
    uprightNow: Boolean = false,
    /** Shifts the subtitles by (seconds), then reloads at (position); null when the episode isn't made here. */
    onShift: ((Double, Double) -> Unit)? = null,
    /** A player already opened on [episode] (the feed's next page, buffered while the last one played); released here. */
    preloaded: ExoPlayer? = null,
    /** False: [preloaded] is the caller's to release (a stream's episode remade with another Jimaku file keeps playing). */
    ownsPlayer: Boolean = true,
    /** Discover's stream without a PC: the late fit moves the lines through it ([SceneController.shift]). */
    onController: (SceneController) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember {
        preloaded ?: io.github.pedrubik2000.kumapie.player.videoPlayer(context, episode.lang).apply { // several audio tracks: its language's
            // Its own subtitle tracks off: kumapie draws the lines (a CR file's English track showed over them).
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
            setMediaItem(MediaItem.fromUri(episode.video))
            prepare()
        }
    }
    val ctl = remember { SceneController(episode, player, settings, backend) }
    remember(ctl) { onController(ctl) }
    // kumapie's own cards: the carded words heard in each line played to its end (exposures).
    remember(ctl) { library.languages.of(ctl.lang).known.listen(ctl, library.settings) }
    ColoursBackOn(library, ctl)
    val picker = remember { WordPicker(ctl, backend, scope) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    var options by remember { mutableStateOf(false) }
    var sceneList by remember { mutableStateOf(false) }
    var resumeAfter by remember { mutableStateOf(false) }
    val playerView = remember { arrayOfNulls<PlayerView>(1) }
    var seekStep by remember { mutableIntStateOf(settings.seekStep) }
    // Text selected in the subtitles, for the personal dictionary.
    var selected by remember { mutableStateOf<String?>(null) }
    // Each word's last rating from the word card ("Answered: Good", Undo), kept while the episode is open.
    val ratings: Ratings = remember { androidx.compose.runtime.mutableStateMapOf() }
    // kuma3's whole queue read again after a rating, in the background (big collections: seconds); not cancelled with the word card.
    val queueScope = rememberCoroutineScope()
    val queueBusy = remember { mutableStateOf(false) } // while it runs, no rating (it would read a queue from before)
    // Rated cards waiting to take the line they were rated on (RateFlow.leave): when the player closes, not at each scene,
    // as on the TV: each move cuts the line's audio from the stream playing, and that broke a stream (Chromecast, 2026-11-19).
    val rateFlow = remember { io.github.pedrubik2000.kumapie.lang.RateFlow(library.languages.of(ctl.lang).known, library.miner) }
    // Leaving a scene you rated in: the due queue read once (a card may come back); its ratings' Undo ends there.
    LaunchedEffect(ctl.scene.index) {
        if (ratings.isEmpty()) return@LaunchedEffect
        ratings.clear()
        queueBusy.value = true
        queueScope.launch {
            try { rateFlow.sceneLeft(); repaintWords(ctl, library.languages.of(ctl.lang).known) } finally { queueBusy.value = false }
        }
    }
    var flash by remember { mutableStateOf<String?>(null) } // "Replay line" etc., shown briefly in the middle
    var flashAt by remember { mutableLongStateOf(0L) }
    fun flash(text: String) { flash = text; flashAt = SystemClock.uptimeMillis() }

    DisposableEffect(Unit) {
        io.github.pedrubik2000.kumapie.data.Playing.on = true
        WordMining.enter(episode.id)
        onDispose {
            WordMining.leave(episode.id)
            io.github.pedrubik2000.kumapie.data.Playing.on = false
            ctl.tick()
            ctl.report()
            picker.release()
            if (ownsPlayer) player.release()
            // Leaving the player: every rated card takes its line (kumapie_plan.md 37b), now that the stream stopped.
            // ponytail: fire-and-forget scope; if the app is killed within those seconds the card keeps its old scene.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { rateFlow.leave(); io.github.pedrubik2000.kumapie.lang.DeviceSync.soon(context) }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player.pause()
                ctl.tick()
                ctl.report()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        ctl.begin(paused = startPaused) // opened from the i+1 list: wait on the scene, to mine from it
        while (true) {
            ctl.tick()
            delay(40)
        }
    }
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.uptimeMillis(); delay(250) } }
    // Japanese: Sudachi and Jiten's splitter ready before the first tap (a few seconds). Made at the first pause after
    // the player's first frames: during playback it held the subtitles; paused, nothing moves.
    LaunchedEffect(Unit) {
        delay(3_000)
        androidx.compose.runtime.snapshotFlow { ctl.playing }.first { !it }
        if (ctl.lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching { library.languages.japanese.model.words(listOf("準備")) }
            }
        }
    }
    val closeCard = { picker.close(); if (resumeAfter) { resumeAfter = false; if (!ctl.playing) ctl.togglePlay() } }
    BackHandler { if (picker.isOpen) closeCard() else onBack() }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    subtitleView?.visibility = android.view.View.GONE // kumapie draws the lines; a stream's own track can be on (its fit)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                    playerView[0] = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // A tap on the video or on the subtitles: closes the word card, else play/pause.
        val videoTap = {
            when {
                picker.isOpen -> closeCard()
                else -> ctl.togglePlay()
            }
        }
        // The gestures on the video. Subtitles and the card sit above and take their own taps.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { videoTap() },
                        onDoubleTap = { p ->
                            picker.close()
                            ctl.replayLine(); flash(tr("↺ line"))
                        },
                    )
                }
                .pointerInput(Unit) {
                    // Swipe left = next scene, right = previous, upright too (user, 2026-10-11). The video seeks.
                    var d = 0f
                    val end = {
                        val min = 60.dp.toPx()
                        if (d < -min) { picker.close(); ctl.nextScene() }
                        if (d > min) { picker.close(); ctl.previousScene() }
                    }
                    detectHorizontalDragGestures(onDragStart = { d = 0f }, onDragEnd = end) { _, amount -> d += amount }
                },
        )

        val barVisible = picker.isOpen || !ctl.playing
        if (barVisible) Column {
            TopBar(ctl, onBack = onBack, onOptions = { options = true }, onScenes = { sceneList = true })
        }
        // Back / forward [seekStep] seconds either side of the middle, while the bar shows (paused, or just tapped).
        if (barVisible && !picker.isOpen) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                val (back, forward) = when (seekStep) {
                    5 -> Icons.Default.Replay5 to Icons.Default.Forward5
                    30 -> Icons.Default.Replay30 to Icons.Default.Forward30
                    else -> Icons.Default.Replay10 to Icons.Default.Forward10
                }
                IconButton(onClick = { ctl.seekBy(-seekStep.toDouble()) }, Modifier.size(64.dp).then(OverVideo)) {
                    Icon(back, tr("Back %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
                }
                Box(Modifier.size(80.dp).then(if (ctl.playing) Modifier else OverVideo), contentAlignment = Alignment.Center) {
                    if (!ctl.playing) Icon(Icons.Default.PlayArrow, null, tint = Colors.text, modifier = Modifier.size(48.dp))
                }
                IconButton(onClick = { ctl.seekBy(seekStep.toDouble()) }, Modifier.size(64.dp).then(OverVideo)) {
                    Icon(forward, tr("Forward %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
                }
            }
        }
        // The episode's timeline with times, under the subtitles (user 2026-11-17: a real bar); drag to seek.
        if (barVisible && !picker.isOpen) {
            // Before the video is ready its length is unknown: the last scene's end (ctl.position redraws this, then it's exact).
            val total = player.duration.takeIf { it > 0 }?.div(1000.0) ?: ctl.scenes.lastOrNull()?.end?.takeIf { it > 0 }
            if (total != null) Timeline(ctl.position, total, ctl::seekTo, Modifier.align(Alignment.BottomCenter))
        }
        // Skip intro / ending: in a long stretch without lines (its own composable: it reads the position every tick).
        if (!picker.isOpen) SkipButton(ctl, Modifier.align(Alignment.BottomEnd).padding(24.dp).padding(bottom = if (barVisible) 32.dp else 0.dp), onEnding = onBack)

        Subtitles(ctl, picker, onAnchor = { anchor = it }, onTap = { tap ->
            when (tap) {
                is SubtitleTap.Word -> { val was = ctl.playing; if (tapWord(ctl, picker, tap.line, tap.seg)) resumeAfter = was }
                SubtitleTap.Box -> videoTap()
            }
        }, onSelect = { selected = it }, lift = if (settings.subtitleStyleOpen) (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.55f).dp else 0.dp,
            marks = WordMining.marks)
        if (picker.isOpen && picker.cardOpen) anchor?.let {
            WordCardA(library, ctl, picker, it, { playerView[0] }, ratings, rateFlow, queueScope, queueBusy, closeCard)
        }
        if (!picker.isOpen) MiningChip(context.applicationContext, library, ctl, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 100.dp))

        if (flash != null && now - flashAt < 900) {
            Text(flash ?: "", color = Colors.text, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)
                .background(Color(0xCC000000)).padding(horizontal = 18.dp, vertical = 8.dp))
        }
    }

    // A no-PC episode (made from Jimaku's lines as it streamed) moves where it plays; nothing on disk to reload.
    // Kept for next time on this device (DiscoverScreen's alone_off_<id>, the shift its lines start from), as on the TV.
    val shiftsHere = onShift == null && episode.id.startsWith("alone:")
    var shiftedHere by remember { androidx.compose.runtime.mutableDoubleStateOf(if (shiftsHere) io.github.pedrubik2000.kumapie.lang.AloneStream.nudge(settings.prefs, episode.id) else 0.0) }
    var reporting by remember { mutableStateOf(false) }
    if (options) {
        StyleAwareSheet(settings, { options = false }) {
            if (settings.subtitleStyleOpen) SubtitleStyleList(ctl) else Options(ctl, seekStep, { seekStep = it; settings.seekStep = it }, if (onUpright == null) null else ({ options = false; onUpright() }), uprightNow,
                onShift?.let { f -> { secs: Double -> options = false; ctl.report(); f(secs, ctl.position) } }
                    ?: if (shiftsHere) ({ secs: Double ->
                        io.github.pedrubik2000.kumapie.lang.AloneStream.shift(ctl, settings.prefs, secs); shiftedHere += secs // shared with the TV
                    }) else null,
                onShift?.let { library.local.shifted(episode.id) } ?: shiftedHere.takeIf { shiftsHere },
                if (shiftsHere) ({ io.github.pedrubik2000.kumapie.lang.AloneStream.reset(ctl, settings.prefs); shiftedHere = 0.0 }) else null,
                { options = false; reporting = true })
        }
    }
    if (reporting) SubReportDialog(ctl, settings.prefs, onShift?.let { library.local.shifted(episode.id) }) { reporting = false }
    if (sceneList) {
        LookSheet({ sceneList = false }) {
            SceneList(ctl, onPick = { i -> sceneList = false; picker.close(); ctl.playScene(i) })
        }
    }
    selected?.let { text ->
        LookSheet({ selected = null }, androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            PersonalEntrySheet(library, ctl.lang, text, onDone = {
                selected = null
                // The new word at once, in its colour. A deleted one stays split as it is until the episode opens again.
                val joined = library.yomitan.personal.joinScenes(ctl.lang.code, ctl.scenes)
                ctl.rejoin(joined, io.github.pedrubik2000.kumapie.lang.PersonalDictionary.newKeys(joined, ctl.words.keys))
                repaintWords(ctl, library.languages.of(ctl.lang).known)
            })
        }
    }
}

/** "Skip intro" / "Skip ending" while [SceneController.skipTarget] has somewhere to go; the ending closes the player. */
@Composable
private fun SkipButton(ctl: SceneController, modifier: Modifier, onEnding: () -> Unit) {
    val target by remember { androidx.compose.runtime.derivedStateOf { ctl.skipTarget() } }
    val ending by remember { androidx.compose.runtime.derivedStateOf { ctl.skipIsEnding() } }
    if (target == null) return
    Pill(if (ending) tr("Skip ending") else tr("Skip intro"), { if (ending) { ctl.seekTo(Double.MAX_VALUE); onEnding() } else ctl.skip() }, modifier, primary = true)
}

/** A round control over the video: dark see-through with the Glass border (white glass alone vanished on bright frames). */
private val OverVideo = Modifier.background(Color(0xB3000000))
