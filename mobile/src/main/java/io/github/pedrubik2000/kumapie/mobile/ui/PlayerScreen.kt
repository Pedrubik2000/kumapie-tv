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

@Composable
fun PlayerScreen(library: Library, show: Show, episode: Episode, startAt: Double? = null, onBack: () -> Unit) {
    var upright by remember { mutableStateOf(library.settings.upright) }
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
            else -> key(System.identityHashCode(d)) {
                ScenePlayer(library, library.settings, library.backend(d.lang), d, startPaused = startAt != null, onBack,
                    onUpright = { upright = !upright; library.settings.upright = upright }, uprightNow = upright,
                    discussion = io.github.pedrubik2000.kumapie.player.EpisodeDiscussion.numbered(show.title, episode.number, episode.season),
                    onShift = if (!io.github.pedrubik2000.kumapie.mobile.local.LocalEpisodes.isLocal(d.id)) null else ({ secs, at ->
                        library.local.shift(d.id, secs)
                        detail = null
                        scopeShift.launch {
                            runCatching { library.episode(episode.id) }.onSuccess { detail = it.copy(resume = at) }
                        }
                    }))
            }
        }
    }
}

@Composable
private fun FullScreenLandscape() = FullScreen(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)

@Composable
internal fun FullScreen(orientation: Int) {
    val activity = LocalContext.current as Activity
    val view = LocalView.current
    DisposableEffect(Unit) {
        activity.requestedOrientation = orientation
        val bars = WindowCompat.getInsetsController(activity.window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScenePlayer(
    library: Library,
    settings: Settings,
    backend: Backend,
    episode: EpisodeDetail,
    startPaused: Boolean, onBack: () -> Unit,
    onUpright: (() -> Unit)? = null, uprightNow: Boolean = false,
    onShift: ((Double, Double) -> Unit)? = null,
    preloaded: ExoPlayer? = null,
    ownsPlayer: Boolean = true,
    onController: (SceneController) -> Unit = {}, fix: io.github.pedrubik2000.kumapie.player.JimakuFix? = null,
    discussion: io.github.pedrubik2000.kumapie.player.EpisodeDiscussion? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember {
        preloaded ?: io.github.pedrubik2000.kumapie.player.videoPlayer(context, episode.lang).apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
            setMediaItem(MediaItem.fromUri(episode.video))
            prepare()
        }
    }
    val ctl = remember { SceneController(episode, player, settings, backend) }
    LaunchedEffect(ctl) { io.github.pedrubik2000.kumapie.lang.findSongs(ctl, player, settings.prefs) }
    remember(ctl) { onController(ctl) }
    remember(ctl) { library.languages.of(ctl.lang).known.listen(ctl, library.settings) }
    ColoursBackOn(library, ctl)
    val picker = remember { WordPicker(ctl, backend, scope) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    var options by remember { mutableStateOf(false) }
    var sceneList by remember { mutableStateOf(false) }
    var resumeAfter by remember { mutableStateOf(false) }
    var hdOpen by remember { mutableStateOf(false) }
    val hachidoriTap = hachidoriTaps(library, ctl, { resumeAfter = true }) { hdOpen = false; if (resumeAfter) { resumeAfter = false; if (!ctl.playing) ctl.togglePlay() } }
    val playerView = remember { arrayOfNulls<PlayerView>(1) }
    var seekStep by remember { mutableIntStateOf(settings.seekStep) }
    var selected by remember { mutableStateOf<String?>(null) }
    val ratings: Ratings = remember { androidx.compose.runtime.mutableStateMapOf() }
    val queueScope = rememberCoroutineScope()
    val queueBusy = remember { mutableStateOf(false) }
    val rateFlow = remember { io.github.pedrubik2000.kumapie.lang.RateFlow(library.languages.of(ctl.lang).known, library.miner) }
    LaunchedEffect(ctl.scene.index) {
        if (ratings.isEmpty()) return@LaunchedEffect
        ratings.clear()
        queueBusy.value = true
        queueScope.launch {
            try { rateFlow.sceneLeft(); repaintWords(ctl, library.languages.of(ctl.lang).known) } finally { queueBusy.value = false }
        }
    }
    var flash by remember { mutableStateOf<String?>(null) }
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
            io.github.pedrubik2000.kumapie.player.AudioAwake.stop()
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
        ctl.begin(paused = startPaused)
        while (true) {
            ctl.tick()
            delay(40)
        }
    }
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.uptimeMillis(); delay(250) } }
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
    BackHandler { if (hdOpen) { hdOpen = false; io.github.pedrubik2000.kumapie.mobile.HachidoriMode.of(context).hidePopup(); if (resumeAfter) { resumeAfter = false; if (!ctl.playing) ctl.togglePlay() } } else if (picker.isOpen) closeCard() else onBack() }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    subtitleView?.visibility = android.view.View.GONE
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                    playerView[0] = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        val videoTap = {
            when {
                picker.isOpen -> closeCard()
                else -> ctl.togglePlay()
            }
        }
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
        if (barVisible && !picker.isOpen) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                val (back, forward) = when (seekStep) {
                    5 -> Icons.Default.Replay5 to Icons.Default.Forward5
                    30 -> Icons.Default.Replay30 to Icons.Default.Forward30
                    else -> Icons.Default.Replay10 to Icons.Default.Forward10
                }
                IconButton(onClick = { ctl.step(false) }, Modifier.size(64.dp).then(OverVideo)) {
                    Icon(back, tr("Back %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
                }
                Box(Modifier.size(80.dp).then(if (ctl.playing) Modifier else OverVideo), contentAlignment = Alignment.Center) {
                    if (!ctl.playing) Icon(Icons.Default.PlayArrow, null, tint = Colors.text, modifier = Modifier.size(48.dp))
                }
                IconButton(onClick = { ctl.step(true) }, Modifier.size(64.dp).then(OverVideo)) {
                    Icon(forward, tr("Forward %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
                }
            }
        }
        if (barVisible && !picker.isOpen) {
            val total = player.duration.takeIf { it > 0 }?.div(1000.0) ?: ctl.scenes.lastOrNull()?.end?.takeIf { it > 0 }
            if (total != null) Timeline(ctl.position, total, ctl::seekTo, Modifier.align(Alignment.BottomCenter))
        }
        if (!picker.isOpen) SkipButton(ctl, Modifier.align(Alignment.BottomEnd).padding(24.dp).padding(bottom = if (barVisible) 32.dp else 0.dp), onEnding = onBack)

        Subtitles(ctl, picker, onAnchor = { anchor = it }, onTap = { tap ->
            when (tap) {
                is SubtitleTap.Word -> if (hachidoriTap?.invoke(tap) == true) hdOpen = true else { val was = ctl.playing; if (tapWord(ctl, picker, tap.line, tap.seg)) resumeAfter = was }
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

    val shiftsHere = onShift == null && io.github.pedrubik2000.kumapie.data.StreamedEpisode.isOne(episode.id)
    var shiftedHere by remember { androidx.compose.runtime.mutableDoubleStateOf(if (shiftsHere) io.github.pedrubik2000.kumapie.lang.AloneStream.nudge(settings.prefs, episode.id) else 0.0) }
    var reporting by remember { mutableStateOf(false) }
    if (options) {
        StyleAwareSheet(settings, { options = false }) {
            if (settings.subtitleStyleOpen) SubtitleStyleList(ctl) else Options(ctl, player, seekStep, { seekStep = it; settings.seekStep = it }, if (onUpright == null) null else ({ options = false; onUpright() }), uprightNow,
                onShift?.let { f -> { secs: Double -> options = false; ctl.report(); f(secs, ctl.position) } }
                    ?: if (shiftsHere) ({ secs: Double ->
                        io.github.pedrubik2000.kumapie.lang.AloneStream.shift(ctl, settings.prefs, secs); shiftedHere += secs
                    }) else null,
                onShift?.let { library.local.shifted(episode.id) } ?: shiftedHere.takeIf { shiftsHere },
                if (shiftsHere) ({ io.github.pedrubik2000.kumapie.lang.AloneStream.reset(ctl, settings.prefs); shiftedHere = 0.0 }) else null,
                { options = false; reporting = true }, fix, discussion ?: remember(episode.id) { io.github.pedrubik2000.kumapie.player.EpisodeDiscussion.of(episode.show, episode.id) })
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
                val joined = library.yomitan.personal.joinScenes(ctl.lang.code, ctl.scenes)
                ctl.rejoin(joined, io.github.pedrubik2000.kumapie.lang.PersonalDictionary.newKeys(joined, ctl.words.keys))
                repaintWords(ctl, library.languages.of(ctl.lang).known)
            })
        }
    }
}

@Composable
private fun SkipButton(ctl: SceneController, modifier: Modifier, onEnding: () -> Unit) {
    val target by remember { androidx.compose.runtime.derivedStateOf { ctl.skipTarget() } }
    val ending by remember { androidx.compose.runtime.derivedStateOf { ctl.skipIsEnding() } }
    if (target == null) return
    Pill(if (ending) tr("Skip ending") else tr("Skip intro"), { ctl.skip(); if (ctl.nearEnd()) onEnding() }, modifier, primary = true)
}

private val OverVideo = Modifier.background(Color(0xB3000000))
