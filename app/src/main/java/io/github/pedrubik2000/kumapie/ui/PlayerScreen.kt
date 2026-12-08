package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.profile
import io.github.pedrubik2000.kumapie.i18n.tr
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.keys
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.player.Action
import io.github.pedrubik2000.kumapie.player.KeyHandler
import io.github.pedrubik2000.kumapie.player.KeyContext
import io.github.pedrubik2000.kumapie.player.keyMapOf
import io.github.pedrubik2000.kumapie.player.ratingOf
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.cuesNow
import io.github.pedrubik2000.kumapie.player.WordPicker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(api: Api, settings: Settings, show: Show, episode: Episode, onClose: () -> Unit) {
    val player = rememberPlayer(api.videoUrl(episode.id), episode.resume)
    var detail by remember { mutableStateOf<EpisodeDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val personal = io.github.pedrubik2000.kumapie.lang.PersonalDictionary.get(context)
    LaunchedEffect(attempt) {
        error = null
        personal.sync(api::personalDictionary)
        runCatching { api.episode(episode.id) }.onSuccess { e ->
            detail = personal.join(joinNames(context, settings, e))
        }.onFailure { error = it.message ?: it.toString() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            error != null -> ErrorBox(error!!, onRetry = { attempt++ }, onSettings = onClose)
            detail == null -> Text("${show.title} · ${episode.title}", color = Colors.dim, fontSize = 22.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center))
            else -> ScenePlayer(api, settings, detail!!.copy(show = show.title), onClose, player = player)
        }
    }
}

@Composable
fun rememberPlayer(video: String, resume: Double?, lang: String? = null): ExoPlayer {
    val context = LocalContext.current
    val player = remember {
        io.github.pedrubik2000.kumapie.player.videoPlayer(context, lang).apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
            setMediaItem(MediaItem.fromUri(video), ((resume ?: 0.0) * 1000).toLong())
            prepare()
        }
    }
    DisposableEffect(Unit) { io.github.pedrubik2000.kumapie.data.Playing.on = true; onDispose { io.github.pedrubik2000.kumapie.data.Playing.on = false; player.release(); io.github.pedrubik2000.kumapie.player.AudioAwake.stop(); io.github.pedrubik2000.kumapie.torrent.TorrentEngine.release(player); io.github.pedrubik2000.kumapie.Restart.playerDisposed() } }
    return player
}

@Composable
fun ScenePlayer(api: io.github.pedrubik2000.kumapie.data.Backend, settings: Settings, episode: EpisodeDetail, onClose: () -> Unit, onPlayer: (ExoPlayer) -> Unit = {},
                player: ExoPlayer = rememberPlayer(episode.video, episode.resume, episode.lang),
                onController: (SceneController) -> Unit = {}, video: PlayerView? = null, jump: EpisodeJump? = null, finale: FinaleState? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { onPlayer(player) }
    val ctl = remember { SceneController(episode, player, settings, api) }
    LaunchedEffect(ctl) { io.github.pedrubik2000.kumapie.lang.findSongs(ctl, player, settings.prefs) }
    remember(ctl) { onController(ctl) }
    remember(ctl) { tvLanguages(context, settings).of(ctl.lang).known.listen(ctl, settings) }
    val rating = remember { TvRating() }
    val card = remember { TvCardState() }
    LaunchedEffect(ctl.plainWords) { openCards(context, settings, ctl) }
    val picker = remember { WordPicker(ctl, api, scope).apply {
        stops = { io.github.pedrubik2000.kumapie.lang.Noise.opensCard(it, ctl.lang) }
        looked = { w -> loggedWord(ctl, this, w).let { e -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { io.github.pedrubik2000.kumapie.lang.WordLog.of(context).look(e, playableQuery(context, e.episode)) } } }
    } }
    var options by remember { mutableStateOf(false) }
    var edge by remember { mutableStateOf<Int?>(null) }
    var going by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<Int?>(null) }
    fun openCard(step: Int) { ctl.pause(); if (step > 0 && finale?.on == true) { finale.shown = true; return }; going = false; failed = null; edge = step }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    val focus = remember { FocusRequester() }
    fun openPicker() {
        if (!picker.open() && ctl.cuesNow().isNotEmpty()) Toast.makeText(context, tr("No words in this line"), Toast.LENGTH_SHORT).show()
    }
    val seenKey = "help_seen_${settings.profile}"
    var help by remember { mutableStateOf(settings.showHelp && !settings.prefs.getBoolean(seenKey, false)) }
    LaunchedEffect(help) { if (help) settings.prefs.edit().putBoolean(seenKey, true).apply() }
    var helpKey by remember { mutableStateOf<Int?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    fun canGo(step: Int, j: EpisodeJump) = (if (step > 0) j.canNext else j.canPrev) && failed != step
    fun cardPress(code: Int, repeat: Int, step: Int, j: EpisodeJump) = when (cardKey(code, repeat, step, canGo(step, j))) {
        CardKey.GO -> if (going) Unit else { going = true; said = null; j.go(step, { said = it }) { going = false; failed = step } }
        CardKey.BACK_TO_LINE -> { edge = null; ctl.replayLine() }
        CardKey.CLOSE -> { edge = null; helpKey = code }
        null -> Unit
    }
    val watchBindings = remember { settings.keys(KeyContext.WATCH) }
    val pickerBindings = remember { settings.keys(KeyContext.PICKER) }
    val watchKeys = remember { keyMapOf(KeyContext.WATCH, watchBindings) }
    val pickerKeys = remember { keyMapOf(KeyContext.PICKER, pickerBindings) }
    LaunchedEffect(picker.line, picker.seg, picker.cardOpen, picker.isOpen) {
        rating.since = System.currentTimeMillis()
        rating.open = false
        if (picker.cardOpen || !picker.isOpen) rating.fresh = false
    }
    val keys = remember {
        KeyHandler({ if (picker.isOpen) pickerKeys else watchKeys }) { action ->
            if (rating.open) {
                val ease = ratingOf(action)
                if (ease != null) rateWord(context, api, settings, ctl, picker, scope, rating, ease, playerView) else if (action == Action.PICK_CLOSE) rating.open = false
                return@KeyHandler
            }
            when (action) {
                Action.PLAY_PAUSE -> ctl.togglePlay()
                Action.NEXT_SCENE -> when { ctl.skipTarget() != null -> ctl.skip(); opensCard(action, ctl.index, ctl.scenes.lastIndex, false, jump) != null && ctl.stepEnds() -> openCard(1); else -> ctl.step(true) }
                Action.PREVIOUS_SCENE -> if (opensCard(action, ctl.index, ctl.scenes.lastIndex, false, jump) != null && ctl.position < 1) openCard(-1) else ctl.step(false)
                Action.REPLAY_LINE -> ctl.replayLine()
                Action.REPLAY_SCENE -> ctl.replayScene()
                Action.CYCLE_SUBTITLES -> ctl.cycleSubtitles()
                Action.TOGGLE_GERMAN -> ctl.toggleTarget()
                Action.TOGGLE_ENGLISH -> ctl.toggleEnglish()
                Action.SLOW -> ctl.toggleSlow()
                Action.PAUSE_AT_SCENE_END -> ctl.togglePauseAtSceneEnd()
                Action.OPTIONS -> options = true
                Action.HELP -> help = true
                Action.WORD_PICKER -> openPicker()
                Action.PICK_LEFT -> picker.left()
                Action.PICK_RIGHT -> picker.right()
                Action.PICK_LEFT_COLOURED -> picker.left(coloured = true)
                Action.PICK_RIGHT_COLOURED -> picker.right(coloured = true)
                Action.PICK_UP -> card.press(action, picker.cardOpen && !picker.inDef && ctl.lang == Lang.JAPANESE, picker::up)
                Action.PICK_DOWN -> card.press(action, picker.cardOpen && !picker.inDef && ctl.lang == Lang.JAPANESE, picker::down)
                Action.PICK_AUDIO -> if (card.focus >= 0 && picker.cardOpen) card.activate()
                    else if (picker.cardOpen && !picker.inDef && pickedCard(ctl, picker)?.second in RATEABLE) rating.open = true
                    else picker.hearAgain()
                Action.PICK_HEAR -> picker.hearAgain()
                Action.PICK_REPLAY_LINE, Action.PICK_READING -> picker.replayLine()
                Action.PICK_MARK_KNOWN -> picker.toggleKnown()
                Action.PICK_MINE -> if (rating.fresh) undoRating(context, api, settings, ctl, scope, rating)
                    else mineWord(context, api, settings, ctl, picker, scope, playerView, card.focusedHead())
                Action.PICK_UNDO -> undoRating(context, api, settings, ctl, scope, rating)
                Action.PICK_CLOSE -> picker.close()
            }
        }
    }

    var playError by remember { mutableStateOf<String?>(null) }
    var reconnecting by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (!io.github.pedrubik2000.kumapie.player.DecodeRetry.recovered(player, error)) playError = error.errorCodeName
                else reconnecting = io.github.pedrubik2000.kumapie.player.DecodeRetry.reopening(error)
            }

            override fun onPlaybackStateChanged(state: Int) { if (state == androidx.media3.common.Player.STATE_READY) reconnecting = false }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    val view = LocalView.current
    if (video == null) MatchFrameRate(player)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            ctl.tick()
            ctl.report()
            picker.release()
            moveRated(rating)
            syncAnkiLater(context, settings, ctl)
            view.keepScreenOn = false
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    player.pause()
                    ctl.tick()
                    ctl.report()
                    options = false
                    picker.close()
                }
                Lifecycle.Event.ON_RESUME -> runCatching { focus.requestFocus() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            ctl.tick()
            delay(40)
        }
    }
    var begun by remember { mutableStateOf(false) }
    LaunchedEffect(help) {
        when {
            help && begun -> ctl.pause()
            !help && !begun -> { begun = true; ctl.begin() }
        }
    }
    var backAt by remember { mutableStateOf(0L) }
    BackHandler {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - backAt < BACK_AGAIN_MS) onClose()
        else { backAt = now; Toast.makeText(context, tr("Back again to leave"), Toast.LENGTH_SHORT).show() }
    }
    val subtitleGap = rememberSubtitleGap(player)

    Box(
        Modifier.fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent {
                val k = it.nativeKeyEvent
                when {
                    finale?.shown == true -> false
                    help -> {
                        if (k.action == android.view.KeyEvent.ACTION_DOWN) { help = false; helpKey = k.keyCode }
                        true
                    }
                    helpKey == k.keyCode && k.action == android.view.KeyEvent.ACTION_UP -> { helpKey = null; true }
                    edge != null && k.keyCode !in VOLUME_KEYS -> {
                        if (k.action == android.view.KeyEvent.ACTION_DOWN) edge?.let { step -> jump?.let { cardPress(k.keyCode, k.repeatCount, step, it) } }
                        true
                    }
                    options -> false
                    else -> keys.handle(k)
                }
            }
            .focusable(),
    ) {
        if (video != null) remember(video) { playerView = video } else AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    isFocusable = false
                    subtitleView?.visibility = android.view.View.GONE
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(android.graphics.Color.BLACK)
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                }.also { playerView = it }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if ((!ctl.playing || picker.isOpen) && TvMining.note == null) BareTopBar(ctl, title = shortTitle(ctl.episode.show))
        Subtitles(ctl, picker, onAnchor = { anchor = it }, aboveBox = true, bottomGap = subtitleGap, bare = true, endShare = if (settings.subtitleStyleOpen) STYLE_SHARE else 0f)
        if (picker.isOpen && ctl.lang == Lang.JAPANESE) TvLookAheadEffect(settings, ctl, picker)
        if (picker.isOpen && picker.cardOpen) anchor?.let {
            val japanese = ctl.lang == Lang.JAPANESE
            JapaneseText(japanese) {
                if (!japanese) MeaningCard(ctl, picker, it, container = Modifier.background(Color.Black), heading = Arcade.label, footer = if (rating.open) ({ RateRow() }) else null)
                else if (picker.selected?.word != null) TvJapaneseCard(settings, ctl, picker, it, card, rating)
            }
        }
        if (options) PlayerOptions(ctl, onClose = { options = false; focus.requestFocus() },
            onHelp = { options = false; help = true; focus.requestFocus() })
        if (rating.fresh && picker.isOpen) RatedToast(rating, pickerBindings, Modifier.align(Alignment.TopCenter).padding(top = 80.dp))
        val notAtEnd by remember(ctl) { derivedStateOf { ctl.skipTarget() != null || !ctl.stepEnds() } }
        val atStart by remember(ctl) { derivedStateOf { ctl.position < 1 } }
        if ((settings.showHelp || rating.open) && !options && !help && edge == null)
            PlayerHints(ctl, picker, rating, card, watchBindings, pickerBindings, Modifier.align(Alignment.BottomStart),
                nextEnds = opensCard(Action.NEXT_SCENE, ctl.index, ctl.scenes.lastIndex, notAtEnd, jump) != null,
                previousEnds = atStart && opensCard(Action.PREVIOUS_SCENE, ctl.index, ctl.scenes.lastIndex, false, jump) != null)
        if (!picker.isOpen && !options && !help && edge == null) SkipPill(ctl)
        if (help) HelpOverlay(settings, ctl.lang)
        MinedNote()
        val step = edge
        if (step != null && jump != null) EndCard(step, jump, canGo(step, jump), ctl.index + 1, said ?: tr("%1\$d lines · %2\$d min", ctl.scenes.size, ((ctl.scenes.lastOrNull()?.end ?: 0.0) / 60).toInt()))
        if (!picker.isOpen && !options && !help) TopNote(playError?.let { torrentStall() ?: tr("This TV can't play this video (%s).", it) } ?: if (reconnecting) tr("Reconnecting…") else null, error = playError != null)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

private fun torrentStall(): String? = io.github.pedrubik2000.kumapie.torrent.TorrentEngine.run {
    if (status.value?.phase == io.github.pedrubik2000.kumapie.torrent.TorrentPhase.FAILED) line.value else null
}

private const val BACK_AGAIN_MS = 3_000L
private val VOLUME_KEYS = setOf(android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_MUTE)
