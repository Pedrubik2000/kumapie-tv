package io.github.pedrubik2000.kumapie.mobile.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import io.github.pedrubik2000.kumapie.player.LiveLines
import androidx.compose.foundation.layout.size
import androidx.media3.ui.PlayerView
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.DisposableEffect
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.watchReady
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.data.next
import io.github.pedrubik2000.kumapie.data.nextQuery
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

private const val WAIT_AFTER_MS = 1500L
private const val HOLD_MAX_MS = 25_000L

/**
 * A picked Discover file (or, without hash/file/idx, the one the PC got ready for that episode): the PC gets
 * Real-Debrid's link and makes the episode's words (asked every 3 s, its step shown). The video plays as soon as the
 * link exists, plain; when the words are ready the same player goes on in [ScenePlayer] (no new start: from the scene
 * it is in). Until then, SubMiner's way: the Japanese lines live as it plays ([LiveLines]: the file's own track, else
 * Jimaku's file with a ±0.5 s nudge), each one coloured on the phone. At the video's end, [onNext] with the next
 * episode (the PC gets it ready while this one plays).
 */
@Composable
fun WatchScreen(library: Library, query: Map<String, String>, onNext: (Map<String, String>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(tr("Asking the PC…")) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) } // the video's first frame is ready: the waiting panel is over
    var loaded by remember { mutableStateOf(false) } // the video could play (it may still be held for its words)
    var dictWait by remember { mutableStateOf<String?>(null) }
    var videoFailed by remember { mutableStateOf(false) } // the player gave up before its first frame: the panel says so
    var detail by remember { mutableStateOf<EpisodeDetail?>(null) }
    var next by remember { mutableStateOf("") }
    var file by remember { mutableStateOf(query["file"].orEmpty()) }
    var ctl by remember { mutableStateOf<io.github.pedrubik2000.kumapie.player.SceneController?>(null) }
    val player = remember {
        io.github.pedrubik2000.kumapie.player.videoPlayer(context, query["lang"] ?: "ja").apply {
            // As ScenePlayer's own: the episode's audio language, the file's own subtitle tracks off.
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
        }
    }
    DisposableEffect(Unit) { io.github.pedrubik2000.kumapie.data.Playing.on = true; onDispose { io.github.pedrubik2000.kumapie.data.Playing.on = false; player.release(); io.github.pedrubik2000.kumapie.torrent.TorrentEngine.release(player) } } // after ScenePlayer's own dispose (ownsPlayer = false)
    // An addon's link (no PC, kumapie for other people): no polling; Jimaku is asked on the phone with the user's key.
    val alone = remember { StreamStart.of(query, library.settings.prefs) as? StreamStart.Alone }
    val torrent = alone?.url?.startsWith("${io.github.pedrubik2000.kumapie.torrent.TorrentRef.SCHEME}://") == true
    remember { io.github.pedrubik2000.kumapie.lang.SeriesCharacters.openedSoon(context.applicationContext, query["id"].orEmpty()) } // its series' characters, once
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // No PC: lines, words at once, the late fit, the shift and the place, shared with the TV (AloneStream).
    val s = remember {
        alone?.let { io.github.pedrubik2000.kumapie.lang.AloneStream(library.settings.prefs,
            library.discovery as? io.github.pedrubik2000.kumapie.data.Addons, player, query["id"].orEmpty(), query["type"] ?: "series",
            query["show"].orEmpty(), query["title"].orEmpty(), it.url, file) { e -> error = e } }
    }
    val live = remember { s?.live ?: LiveLines(player) { library.api.discoverSubs(query["type"].orEmpty(), query["id"].orEmpty(), file) } }
    DisposableEffect(Unit) { onDispose { s?.leave(); s?.close() } }
    LaunchedEffect(live) { live.run() }
    LaunchedEffect(live.noLines) { if (live.noLines && error == null) error = tr("No Japanese subtitles: none in this file, none on Jimaku") }
    DisposableEffect(Unit) {
        val ended = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) loaded = true
                if (state != Player.STATE_ENDED) return
                if (io.github.pedrubik2000.kumapie.data.notAnEpisode(player.duration)) { error = io.github.pedrubik2000.kumapie.data.notReady(); return }
                // No PC: the next episode's file from the addons (core data/Streaming.kt, shared with the TV); with a PC, its next.
                if (alone == null) { nextQuery(query, next)?.let(onNext); return }
                val addons = library.discovery as? io.github.pedrubik2000.kumapie.data.Addons ?: return
                scope.launch {
                    runCatching { addons.next(query, player.duration) { step = tr("Next: episode %1\$d…", it) } }.onSuccess { it?.let(onNext) }.onFailure { error = it.message ?: it.toString() }
                }
            }

            // Playing, not just buffered: a held link (PC path) is ready long before it may play.
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) ready = true }

            // Plain playback had no word of it: the video just stood still under "Words coming".
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                if (io.github.pedrubik2000.kumapie.player.DecodeRetry.recovered(player, e)) return
                error = tr("The video stopped: %1\$s", e.cause?.message ?: e.message ?: e.errorCodeName)
                videoFailed = true
            }
        }
        player.addListener(ended)
        onDispose { player.removeListener(ended) }
    }
    BackHandler(onBack = onBack)
    if (s != null) {
        LaunchedEffect(Unit) {
            s.warm(library.languages) {} // as the TV: saved cards and a fresh read while the video and lines load
            // Where it was left on this device (no PC to keep it), as the TV does.
            player.setMediaItem(MediaItem.fromUri(s.video), ((alone?.resumeAt ?: 0.0) * 1000).toLong())
            player.prepare()
            playing = true // fetched, held: the scene player starts it once the words are made
            s.keepPlace() // saved as it plays: the word player takes this player over, and releases it
        }
        // As the TV (rememberReady): plain after all when there are no lines, it failed, or 25 s after it could play.
        var late by remember { mutableStateOf(false) }
        LaunchedEffect(loaded) { if (loaded || !torrent) { delay(HOLD_MAX_MS); late = true } }
        LaunchedEffect(late, live.noLines, error) {
            if (detail != null || !(late || live.noLines || error != null)) return@LaunchedEffect
            lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
            player.play()
        }
        // Jimaku's lines are all there: the episode is made at once ([AloneStream.build]); the late fit moves its lines.
        LaunchedEffect(live.lines) {
            if (live.lines.isEmpty()) return@LaunchedEffect
            detail = runCatching {
                s.build(context, library.languages, (player.duration.takeIf { it > 0 } ?: 0L) / 1000.0, { player.currentPosition / 1000.0 }) {
                    dictWait = tr("Words: downloading the Japanese dictionary (once)…")
                }
            }.getOrElse { if (!videoFailed) error = it.message ?: it.toString(); return@LaunchedEffect }
            // The scene player starts it; no scenes: plain, as the PC path.
            if (androidx.compose.runtime.snapshotFlow { ctl }.filterNotNull().first().scenes.isEmpty()) {
                lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
                player.play()
            }
        }
        LaunchedEffect(live.fitted, live.pieces, live.english, live.englishOpen, ctl, ctl?.scenes) { ctl?.let { s.fitLanded(it::shift); s.piecesLanded(it::shift); s.englishLanded(it) } }
    } else LaunchedEffect(Unit) {
        // As the TV: the link is buffered under the waiting panel and plays once the PC's words are there (or after HOLD_MAX_MS).
        var held = false
        // Never starts the sound behind another app: waits until the screen is seen again.
        val start: () -> Unit = { scope.launch {
            lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
            if (!playing) { player.play(); playing = true }
        } }
        runCatching {
            // The polling is shared with the TV (core data/Streaming.kt).
            val r = library.api.watchReady(query, step = { step = it }, url = { u ->
                if (!held) {
                    held = true
                    player.setMediaItem(MediaItem.fromUri(u))
                    player.prepare()
                    scope.launch { delay(HOLD_MAX_MS); start() }
                }
            }, next = { next = it }, file = { file = it })
            val d = library.episode(r.getString("id"))
            live.stop() // the scenes draw the lines now
            val ep = d.copy(video = r.getString("url"), resume = io.github.pedrubik2000.kumapie.data.resumeAt(player.currentPosition / 1000.0, d.resume))
            if (playing) { detail = ep; return@runCatching }
            // Still held: the scene player starts it (begin: its scene, or paused for Primed Listening); no scenes: plain.
            player.seekTo(((ep.resume ?: 0.0) * 1000).toLong())
            playing = true
            detail = ep
            val c = androidx.compose.runtime.snapshotFlow { ctl }.filterNotNull().first()
            if (c.scenes.isEmpty()) { lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }; player.play() }
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it // left the screen: the player is gone
            if (!videoFailed) error = it.message ?: it.toString()
            if (held) start()
        }
    }
    val d = detail
    // "While you wait" over whatever shows until the first frame; not at all when that takes under 1.5 s (no flash).
    // No PC: at once, the video always waits for its words (the held player showed under it for 1.5 s, user 2026-12-03).
    val slow by androidx.compose.runtime.produceState(s != null) { delay(WAIT_AFTER_MS); value = true }
    val stuck = error != null && (!playing || videoFailed) // nothing will play: the panel shows the reason at once
    if (playing) FullScreen( // one call for both: the bars stay hidden from plain to scenes
        if (library.settings.upright) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    // One Box for every stage, the panel last.
    Box(Modifier.fillMaxSize()) {
        Stage(library, player, live, d, playing, error, step, onBack) { ctl = it }
        // The words mean "play now" (begin may stay paused); no PC: once the video could play too, as the TV.
        if (!ready && (d == null || alone != null && !loaded) && (slow || stuck)) {
            val shown = if (s == null) step else when { // the TV's steps (TorrentWait)
                !loaded -> tr("Opening the video…")
                live.lines.isEmpty() -> tr("Finding the Japanese subtitles…")
                live.waitingFit -> tr("Fitting the subtitles…")
                else -> s.step.value ?: dictWait ?: live.fitted?.let { tr("Subtitles fitted %s · colouring the words…", "%+.1f s".format(it)) } ?: tr("Colouring the words…")
            }
            // Held no-PC video: past "Opening the video…" (and the torrent's %) once it could play.
            WaitPanel(library, query, shown, error, playing && !videoFailed && !(s != null && loaded), torrent, d, live.noLines, onBack)
        }
    }
}

/** What shows under the waiting panel: the scene player once the words are made, else the plain video, else black. */
@Composable
private fun Stage(library: Library, player: androidx.media3.exoplayer.ExoPlayer, live: LiveLines, d: EpisodeDetail?,
                  playing: Boolean, error: String?, step: String, onBack: () -> Unit, onController: (io.github.pedrubik2000.kumapie.player.SceneController) -> Unit) {
    if (d != null) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // A new [d] (another Jimaku file fitted: AloneStream) is a new ScenePlayer on the same player.
            androidx.compose.runtime.key(d) { ScenePlayer(library, library.settings, library.backend(d.lang), d, startPaused = false, onBack, preloaded = player, ownsPlayer = false, onController = onController) }
            // The end of the episode still looks for the next one here (the listener above): its failure shown too.
            error?.let {
                Text(it, color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).background(Color(0x99000000), RoundedCornerShape(18.dp)).border(1.dp, Glass.line, RoundedCornerShape(18.dp)).padding(14.dp, 6.dp))
            }
        }
    } else if (playing) { // words failed: the video goes on plain, the reason on top
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // Glass, as the scene player: no stock controls; a tap plays / pauses, paused shows ▶ and the timeline.
            AndroidView({ PlayerView(it).apply { this.player = player; useController = false; subtitleView?.visibility = android.view.View.GONE } },
                Modifier.fillMaxSize(), onRelease = { it.player = null })
            var position by remember { androidx.compose.runtime.mutableDoubleStateOf(0.0) }
            var paused by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { while (true) { position = player.currentPosition / 1000.0; paused = !player.isPlaying; delay(250) } }
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { if (player.isPlaying) player.pause() else player.play() })
            if (paused) {
                Box(Modifier.align(Alignment.Center).size(80.dp).background(Color(0x59000000), CircleShape).border(1.dp, Glass.line, CircleShape),
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.PlayArrow, tr("Play"), tint = Color.White, modifier = Modifier.size(48.dp)) }
                player.duration.takeIf { it > 0 }?.let { Timeline(position, it / 1000.0, { s -> player.seekTo((s * 1000).toLong()) }, Modifier.align(Alignment.BottomCenter)) }
            }
            LiveLine(library, live, Modifier.align(Alignment.BottomCenter))
            Text(io.github.pedrubik2000.kumapie.torrent.torrentMessage(error) ?: tr("Words coming: %1\$s", step), color = Color.White, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).background(Color(0x99000000), RoundedCornerShape(18.dp)).border(1.dp, Glass.line, RoundedCornerShape(18.dp)).padding(14.dp, 6.dp))
        }
    } else Box(Modifier.fillMaxSize().background(Colors.background))
}

/** The live line, its words coloured as the phone knows them (once the splitter is loaded: plain until then). */
@Composable
private fun LiveLine(library: Library, live: LiveLines, modifier: Modifier) {
    val line = live.line
    val styled by androidx.compose.runtime.produceState<AnnotatedString?>(null, line) {
        value = line?.let { AnnotatedString(it) }
        if (line != null) value = withContext(Dispatchers.Default) { runCatching { coloured(library, line) }.getOrNull() } ?: value
    }
    Column(modifier.padding(bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (live.source == "jimaku") Row(verticalAlignment = Alignment.CenterVertically) {
            // Jimaku's file may be timed for another release: nudged by hand, as SubMiner's subtitle delay.
            androidx.compose.material3.TextButton(onClick = { live.offset -= 0.5 }) { Text("−0.5 s", color = Color.White) }
            Text(tr("Jimaku %1\$s s", "%+.1f".format(live.offset)) + (io.github.pedrubik2000.kumapie.lang.AloneStream.fitNote(live)?.let { " · $it" } ?: ""), color = Color.White, fontSize = 13.sp)
            androidx.compose.material3.TextButton(onClick = { live.offset += 0.5 }) { Text("+0.5 s", color = Color.White) }
        }
        styled?.let {
            Text(it, color = Color.White, fontSize = 24.sp, textAlign = TextAlign.Center, lineHeight = 32.sp,
                modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(12.dp, 6.dp))
        }
    }
}

/** [line] split as kumapie splits Japanese, its words not known yet in the unknown colour. */
private fun coloured(library: Library, line: String): AnnotatedString {
    val ja = library.languages.japanese
    val tokens = ja.model.words(listOf(line))[0]
    return buildAnnotatedString {
        var at = 0
        tokens.forEach { t ->
            if (t.begin > at) append(line.substring(at, minOf(t.begin, line.length)))
            withStyle(SpanStyle(color = if (!t.isWord || ja.known.status(t.base) == "k") Color.White else Colors.unknown)) { append(t.surface) }
            at = maxOf(at, t.begin + t.surface.length)
        }
        if (at < line.length) append(line.substring(at))
    }
}
