package io.github.pedrubik2000.kumapie.mobile.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import io.github.pedrubik2000.kumapie.data.isLast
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
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.data.next
import io.github.pedrubik2000.kumapie.data.nextQuery
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.forgetFile
import io.github.pedrubik2000.kumapie.data.rememberFile
import androidx.compose.runtime.collectAsState
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

private const val WAIT_AFTER_MS = 1500L
private const val HOLD_MAX_MS = 25_000L

@Composable
fun WatchScreen(library: Library, query: Map<String, String>, onNext: (Map<String, String>) -> Unit, onBack: () -> Unit, onOpen: (io.github.pedrubik2000.kumapie.data.Found) -> Unit, onSeries: (io.github.pedrubik2000.kumapie.data.Found) -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(tr("Loading…")) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var dictWait by remember { mutableStateOf<String?>(null) }
    var videoFailed by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<EpisodeDetail?>(null) }
    var last by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<Int?>(null) }
    val folderVideo = query["url"]?.startsWith("content:") == true
    LaunchedEffect(query["id"]) {
        if (folderVideo) {
            val id = io.github.pedrubik2000.kumapie.data.Addons.titleOf(query.getValue("id"))
            val found = library.videos.matches.values.firstOrNull { it.id == id } ?: return@LaunchedEffect
            runCatching { if (library.discovery.saved().none { it.id == id }) { library.discovery.save(found, true); library.videos.saved(id) } }
        }
        last = (library.discovery as? io.github.pedrubik2000.kumapie.data.Addons)?.isLast(query["type"] ?: "series", query["id"].orEmpty()) == true
        if (last) (library.discovery as? io.github.pedrubik2000.kumapie.data.Addons)?.lastOfSeries(query["id"].orEmpty())
        media = io.github.pedrubik2000.kumapie.data.mediaOfTitle(io.github.pedrubik2000.kumapie.data.AniListSync.titleOf(query["id"].orEmpty()).orEmpty(), library.settings.prefs)
    }
    var file by remember { mutableStateOf(query["file"].orEmpty()) }
    var ctl by remember { mutableStateOf<io.github.pedrubik2000.kumapie.player.SceneController?>(null) }
    val player = remember {
        io.github.pedrubik2000.kumapie.player.videoPlayer(context, query["lang"] ?: "ja").apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
        }
    }
    DisposableEffect(Unit) { io.github.pedrubik2000.kumapie.data.Playing.on = true; onDispose { io.github.pedrubik2000.kumapie.data.Playing.on = false; player.release(); io.github.pedrubik2000.kumapie.torrent.TorrentEngine.release(player) } }
    val alone = remember { StreamStart.of(query, library.settings.prefs) as? StreamStart.Alone }
    val torrent = alone?.url?.startsWith("${io.github.pedrubik2000.kumapie.torrent.TorrentRef.SCHEME}://") == true
    remember { io.github.pedrubik2000.kumapie.lang.SeriesCharacters.openedSoon(context.applicationContext, query["id"].orEmpty()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val s = remember {
        alone?.let { io.github.pedrubik2000.kumapie.lang.AloneStream(library.settings.prefs,
            library.discovery as? io.github.pedrubik2000.kumapie.data.Addons, player, query["id"].orEmpty(), query["type"] ?: "series",
            query["show"].orEmpty(), query["title"].orEmpty(), it.url, file) { e -> error = e }.also { a ->
                io.github.pedrubik2000.kumapie.lang.PcReports.ready(context); a.addon = query["addon"].orEmpty() } }
    }
    val live = remember { s?.live ?: LiveLines(player) { emptyList() } }
    DisposableEffect(Unit) { onDispose { ctl?.preview?.stop(); s?.leave(); s?.close() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { ctl?.preview?.stop(); s?.leave() }
    LaunchedEffect(live) { live.run() }
    val fix = remember(live) { io.github.pedrubik2000.kumapie.player.JimakuFix(live, library.settings.prefs, query["show"].orEmpty(), io.github.pedrubik2000.kumapie.lang.AloneStream.episodeNumber(query["id"].orEmpty()), file, query["id"]) }
    var why by remember(live) { mutableStateOf<String?>(null) }
    LaunchedEffect(live.noLines) { if (live.noLines) why = error ?: io.github.pedrubik2000.kumapie.data.Jimaku.why(query["show"].orEmpty(), io.github.pedrubik2000.kumapie.lang.AloneStream.episodeNumber(query["id"].orEmpty()), null) }
    DisposableEffect(Unit) {
        val ended = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) loaded = true
                if (state == Player.STATE_READY && !folderVideo && s?.keepsPlace == true && !io.github.pedrubik2000.kumapie.data.notAnEpisode(player.duration) && s.firstFile() && !io.github.pedrubik2000.kumapie.lang.EpisodeSource.ours(query["url"])) library.settings.prefs.rememberFile(query)
                if (state != Player.STATE_ENDED || ctl?.preview?.origin != null) return
                io.github.pedrubik2000.kumapie.lang.SavedEpisodes.of(context.applicationContext).sweep(library.settings.prefs, query["id"])
                if (last) { s?.leave(); (library.discovery as? io.github.pedrubik2000.kumapie.data.Addons)?.finished(query["id"].orEmpty(), query["type"] ?: "series"); finished = true; return }
                if (io.github.pedrubik2000.kumapie.data.notAnEpisode(player.duration)) { error = io.github.pedrubik2000.kumapie.data.notReady(); return }
                if (alone == null) return
                val addons = library.discovery as? io.github.pedrubik2000.kumapie.data.Addons ?: return
                val id = query["id"].orEmpty()
                val type = query["type"] ?: "series"
                val next = library.videos.following(id)?.let { nextQuery(query, listOf(org.json.JSONObject(it))) }
                if (next != null) {
                    addons.done(id, type)
                    onNext(next)
                    return
                }
                if (id.startsWith("folder-")) { onBack(); return }
                scope.launch {
                    runCatching { addons.next(query, player.duration) { step = tr("Next: episode %1\$d…", it) } }.onSuccess { it?.let(onNext) }.onFailure { error = it.message ?: it.toString() }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) ready = true }

            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                if (io.github.pedrubik2000.kumapie.player.DecodeRetry.recovered(player, e)) return
                val said = tr("The video stopped: %1\$s", e.cause?.message ?: e.message ?: e.errorCodeName)
                s?.failed("video: " + (e.cause?.message ?: e.message ?: e.errorCodeName))
                if (io.github.pedrubik2000.kumapie.lang.EpisodeSource.ours(query["url"])) {
                    scope.launch { io.github.pedrubik2000.kumapie.lang.SharePeer.source(context.applicationContext, library.discovery).after(query)?.let(onNext) ?: run { error = said; videoFailed = true } }
                    return
                }
                error = said
                videoFailed = true
                if (!ready && !folderVideo && s?.keepsPlace == true) library.settings.prefs.forgetFile(query["id"].orEmpty())
            }
        }
        player.addListener(ended)
        onDispose { player.removeListener(ended) }
    }
    BackHandler(onBack = onBack)
    if (s != null) {
        LaunchedEffect(Unit) {
            s.warm(library.languages) {}
            player.setMediaItem(MediaItem.fromUri(s.video), ((alone?.resumeAt ?: 0.0) * 1000).toLong())
            player.prepare()
            playing = true
            s.keepPlace { ctl?.preview?.origin != null }
        }
        var late by remember { mutableStateOf(false) }
        LaunchedEffect(loaded) { if (loaded || !torrent) { delay(HOLD_MAX_MS); late = true } }
        LaunchedEffect(late, live.noLines, error) {
            if (detail != null || !(late || live.noLines || error != null)) return@LaunchedEffect
            lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
            player.play()
        }
        LaunchedEffect(live.lines) {
            if (live.lines.isEmpty()) return@LaunchedEffect
            ctl?.preview?.stop()
            detail = runCatching {
                s.build(context, library.languages, (player.duration.takeIf { it > 0 } ?: 0L) / 1000.0, { (ctl?.preview?.origin ?: player.currentPosition) / 1000.0 }) {
                    dictWait = tr("Words: downloading the Japanese dictionary (once)…")
                }
            }.getOrElse { if (!videoFailed) error = it.message ?: it.toString(); return@LaunchedEffect }
            if (androidx.compose.runtime.snapshotFlow { ctl }.filterNotNull().first().scenes.isEmpty()) {
                lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
                player.play()
            }
        }
        LaunchedEffect(live.fitted, live.pieces, live.english, live.englishOpen, ctl, ctl?.scenes) { ctl?.let { s.fitLanded(it::shift); s.piecesLanded(it::shift); s.englishLanded(it) } }
    } else LaunchedEffect(Unit) { error = tr("No file is ready for this episode yet: pick one in its files") }
    val d = detail
    val slow by androidx.compose.runtime.produceState(s != null) { delay(WAIT_AFTER_MS); value = true }
    val stuck = error != null && (!playing || videoFailed)
    if (playing) FullScreen(
        if (library.settings.upright) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    Box(Modifier.fillMaxSize()) {
        Stage(library, player, live, d, playing, error, step, onBack, fix) { ctl = it }
        if (finished) FinishPhone(library.settings, media, io.github.pedrubik2000.kumapie.data.AniListSync.titleOf(query["id"].orEmpty()).orEmpty(), query["show"].orEmpty(), query["type"] ?: "series", onOpen, onSeries, onBack)
        val status = if (torrent && playing) io.github.pedrubik2000.kumapie.torrent.TorrentEngine.status.collectAsState().value else null
        val stage = s?.stage?.value
        val done = buildSet {
            if (s == null) return@buildSet
            val downloading = status?.phase == io.github.pedrubik2000.kumapie.torrent.TorrentPhase.DOWNLOADING
            if (!torrent || downloading || loaded) add(WaitStep.SOURCES)
            if (!torrent || loaded) add(WaitStep.READY)
            if (loaded) add(WaitStep.OPEN)
            if (live.lines.isNotEmpty()) add(WaitStep.SUBS)
            if (d != null || stage != null && stage > io.github.pedrubik2000.kumapie.lang.AloneStream.Stage.ALIGN) add(WaitStep.ALIGN)
            if (d != null || stage != null && stage > io.github.pedrubik2000.kumapie.lang.AloneStream.Stage.WORDS) add(WaitStep.WORDS)
            if (d != null || stage == io.github.pedrubik2000.kumapie.lang.AloneStream.Stage.DONE) add(WaitStep.CARDS)
        }
        val clock = remember { WaitClock(library.settings.prefs, android.os.SystemClock::elapsedRealtime) }
        LaunchedEffect(done) { clock.mark(done) }
        if (!ready && (d == null || alone != null && !loaded) && (slow || stuck)) {
            val real = buildMap { if (status?.phase == io.github.pedrubik2000.kumapie.torrent.TorrentPhase.DOWNLOADING && !loaded) put(WaitStep.READY, status.percent / 100f) }
            val labels = buildMap {
                if (library.settings.plainWords) put(WaitStep.WORDS, tr("Splitting into words"))
                dictWait?.let { put(WaitStep.WORDS, it.removeSuffix("…")) }
                if (stage == io.github.pedrubik2000.kumapie.lang.AloneStream.Stage.CARDS) s?.step?.value?.let { put(WaitStep.CARDS, it.removeSuffix("…")) }
            }
            val held = playing && !videoFailed && !(s != null && loaded)
            val failure = when {
                error != null && !held -> error
                status?.phase == io.github.pedrubik2000.kumapie.torrent.TorrentPhase.FAILED -> io.github.pedrubik2000.kumapie.torrent.waitText(status).let { listOf(it.headline, it.detail).filter(String::isNotEmpty).joinToString(" · ") }
                else -> null
            }
            WaitPanel(library, query, { if (s == null) emptyList() else clock.rows(done, real, labels).filter { !library.settings.plainWords || it.step != WaitStep.CARDS } }, failure, d, live.noLines, onBack)
        }
        if (s != null && live.noLines && d == null) JimakuPanel(fix, why, { why = it }, Modifier.align(Alignment.Center))
    }
}

@Composable
private fun Stage(library: Library, player: androidx.media3.exoplayer.ExoPlayer, live: LiveLines, d: EpisodeDetail?,
                  playing: Boolean, error: String?, step: String, onBack: () -> Unit, fix: io.github.pedrubik2000.kumapie.player.JimakuFix, onController: (io.github.pedrubik2000.kumapie.player.SceneController) -> Unit) {
    if (d != null) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val wide = tabletLandscape()
            val replacing = remember { d } !== d
            androidx.compose.runtime.key(d) { ScenePlayer(library, library.settings, library.backend(d.lang), d, startPaused = wide && replacing && !player.playWhenReady, onBack, preloaded = player, ownsPlayer = false, onController = onController, fix = fix.takeIf { live.source == "jimaku" }) }
            error?.let {
                Text(it, color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).background(Color(0x99000000), RoundedCornerShape(18.dp)).border(1.dp, Glass.line, RoundedCornerShape(18.dp)).padding(14.dp, 6.dp))
            }
        }
    } else if (playing) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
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

@Composable
private fun LiveLine(library: Library, live: LiveLines, modifier: Modifier) {
    val line = live.line
    val styled by androidx.compose.runtime.produceState<AnnotatedString?>(null, line) {
        value = line?.let { AnnotatedString(it) }
        if (line != null) value = withContext(Dispatchers.Default) { runCatching { coloured(library, line) }.getOrNull() } ?: value
    }
    Column(modifier.padding(bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (live.source == "jimaku") Row(verticalAlignment = Alignment.CenterVertically) {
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
