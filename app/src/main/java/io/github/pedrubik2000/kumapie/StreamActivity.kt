package io.github.pedrubik2000.kumapie

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import io.github.pedrubik2000.kumapie.player.LiveLines
import io.github.pedrubik2000.kumapie.ui.rememberPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.common.Player
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.tv.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.data.next
import io.github.pedrubik2000.kumapie.data.forgetFile
import io.github.pedrubik2000.kumapie.data.rememberFile
import io.github.pedrubik2000.kumapie.data.nextQuery
import io.github.pedrubik2000.kumapie.ui.TopNote
import io.github.pedrubik2000.kumapie.data.notAnEpisode
import io.github.pedrubik2000.kumapie.data.notReady
import io.github.pedrubik2000.kumapie.data.EPISODE_MIN_MS
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.Tr
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.KumapieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StreamActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var alone: LiveLines? = null
    private var aloneView: PlayerView? = null
    private var chained = false
    private var leaving = false

    override fun onStart() {
        super.onStart()
        io.github.pedrubik2000.kumapie.data.Playing.on = true
    }

    override fun onStop() {
        io.github.pedrubik2000.kumapie.data.Playing.on = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); io.github.pedrubik2000.kumapie.ui.installPictures()
        io.github.pedrubik2000.kumapie.data.UrlHeaders.of = { io.github.pedrubik2000.kumapie.lang.SharePeer.headers(applicationContext, it) }
        val settings = Settings(this)
        if (savedInstanceState?.getBoolean(LEAVING) == true) return restart(settings)
        if (intent.hasExtra(RESTART)) return if (intent.getStringExtra(RESTART) == token && Restart.wanted(settings)) restart(settings) else finish()
        if (Restart.owed && intent.getBooleanExtra(Restart.INSIDE, false) && Restart.wanted(settings)) { leaving = true; return Restart.pay(this, settings) }
        val video = intent.data?.toString()
        if (savedInstanceState == null) video?.let { Uri.parse(it).getQueryParameter("id") }?.let { io.github.pedrubik2000.kumapie.lang.SeriesCharacters.openedSoon(applicationContext, it) }
        val start = video?.let(Uri::parse)?.takeIf { it.scheme == "kumapie" && it.host in setOf("play", "watch") }?.let { streamStart(query(it), settings.prefs, if (intent.hasExtra(AT)) intent.getDoubleExtra(AT, 0.0) else null) }
        if (start == null) { android.widget.Toast.makeText(this, tr("Can't play this file"), android.widget.Toast.LENGTH_LONG).show(); return finish() }
        Tr.use(settings.menuLanguage)
        val link = Uri.parse(video)
        setContent { KumapieTheme { io.github.pedrubik2000.kumapie.ui.FinaleHost(settings, link.getQueryParameter("id").orEmpty(), link.getQueryParameter("show").orEmpty(), link.getQueryParameter("type") ?: "series", ::finish) { Alone(settings, link, start, it) } } }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        io.github.pedrubik2000.kumapie.ui.Pad.seen(event)
        val live = alone
        val by = when (event.keyCode) { android.view.KeyEvent.KEYCODE_DPAD_UP -> -0.5; android.view.KeyEvent.KEYCODE_DPAD_DOWN -> 0.5; else -> null }
        if (live != null && by != null && live.source == "jimaku" && aloneView?.isControllerFullyVisible != true) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) live.offset += by
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Composable
    private fun Alone(settings: Settings, link: Uri, start: StreamStart.Alone, finale: io.github.pedrubik2000.kumapie.ui.FinaleState) {
        val id = link.getQueryParameter("id").orEmpty()
        val show = link.getQueryParameter("show").orEmpty()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val p = rememberPlayer(start.url, start.resumeAt, "ja")
        val switch = remember(p) { player = p; io.github.pedrubik2000.kumapie.ui.DisplaySwitch() }
        val torrent = start.url.startsWith("${io.github.pedrubik2000.kumapie.torrent.TorrentRef.SCHEME}://")
        var shown by remember { mutableStateOf<io.github.pedrubik2000.kumapie.data.EpisodeDetail?>(null) }
        var note by remember { mutableStateOf<String?>(null) }
        var reconnecting by remember { mutableStateOf(false) }
        var buffering by remember { mutableStateOf(false) }
        val s = remember(p) {
            io.github.pedrubik2000.kumapie.lang.AloneStream(settings.prefs, io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs), p, id,
                link.getQueryParameter("type") ?: "series", show, link.getQueryParameter("title") ?: show,
                start.url, link.getQueryParameter("file").orEmpty(), keepsPlace = !intent.hasExtra(AT)) { note = it }.also { io.github.pedrubik2000.kumapie.lang.PcReports.ready(applicationContext); it.addon = link.getQueryParameter("addon").orEmpty() }
        }
        val live = s.live
        val started = io.github.pedrubik2000.kumapie.ui.rememberReady(p, torrent, shown != null || live.noLines, note != null, switch.hz != null)
        val startedNow by rememberUpdatedState(started)
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { s.leave() }
        DisposableEffect(p) {
            val listener = object : Player.Listener {
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                    reconnecting = false
                    if (!io.github.pedrubik2000.kumapie.player.DecodeRetry.recovered(p, e)) {
                        note = tr("The video stopped: %1\$s", e.cause?.message ?: e.message ?: e.errorCodeName)
                        s.failed("video: " + (e.cause?.message ?: e.message ?: e.errorCodeName))
                        if (!startedNow && s.keepsPlace) settings.prefs.forgetFile(id)
                        if (torrent && !startedNow) io.github.pedrubik2000.kumapie.torrent.TorrentEngine.playerFailed(note.orEmpty())
                        if (io.github.pedrubik2000.kumapie.lang.EpisodeSource.ours(start.url)) scope.launch {
                            io.github.pedrubik2000.kumapie.lang.SharePeer.source(applicationContext, io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs)).after(query(link))?.let { startActivity(intent(this@StreamActivity, it)); finish() }
                        }
                    } else reconnecting = io.github.pedrubik2000.kumapie.player.DecodeRetry.reopening(e)
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY || state == Player.STATE_ENDED) reconnecting = false
                    if (state == Player.STATE_READY && s.keepsPlace && !notAnEpisode(p.duration) && s.firstFile() && !io.github.pedrubik2000.kumapie.lang.EpisodeSource.ours(link.getQueryParameter("url"))) settings.prefs.rememberFile(query(link))
                    if (state == Player.STATE_ENDED && s.keepsPlace) if (finale.on) { s.leave(); finale.shown = true } else scope.launch { playNext(settings, query(link), p.duration) { note = it } }
                }
            }
            p.addListener(listener)
            onDispose {
                p.removeListener(listener)
                s.leave(); s.close()
                io.github.pedrubik2000.kumapie.lang.DeviceSync.soon(applicationContext)
                alone = null; aloneView = null
            }
        }
        LaunchedEffect(s) { s.warm(io.github.pedrubik2000.kumapie.ui.TvMining.languages(applicationContext, settings), { io.github.pedrubik2000.kumapie.ui.JapaneseFonts.family(settings.japaneseFont)?.let { androidx.compose.ui.text.font.createFontFamilyResolver(applicationContext).preload(it) } }); s.keepPlace() }
        LaunchedEffect(live) { live.run() }
        val fix = remember(live) { io.github.pedrubik2000.kumapie.player.JimakuFix(live, settings.prefs, show, io.github.pedrubik2000.kumapie.lang.AloneStream.episodeNumber(id), link.getQueryParameter("file").orEmpty(), id) }
        var why by remember(live) { mutableStateOf<String?>(null) }
        LaunchedEffect(live.noLines) { if (live.noLines) { why = io.github.pedrubik2000.kumapie.data.Jimaku.why(show, io.github.pedrubik2000.kumapie.lang.AloneStream.episodeNumber(id), null); if (note == null) note = why } }
        val label = shownLabel(live); val context = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(live.lines) {
            if (live.lines.isEmpty()) return@LaunchedEffect
            val languages = io.github.pedrubik2000.kumapie.ui.TvMining.languages(context, settings)
            shown = runCatching { s.build(context, languages, (p.duration.takeIf { it > 0 } ?: 0L) / 1000.0, { p.currentPosition / 1000.0 }) { note = tr("Words: downloading the Japanese dictionary (once)…") } }
                .getOrElse { note = wordsFailed(it); return@LaunchedEffect }
        }
        var ctl by remember { mutableStateOf<io.github.pedrubik2000.kumapie.player.SceneController?>(null) }
        LaunchedEffect(live.fitted, live.pieces, live.english, live.englishOpen, ctl, ctl?.scenes) { ctl?.let { s.fitLanded(it::shift); s.piecesLanded(it::shift); s.englishLanded(it) } }
        val ready = shown?.takeIf { started }
        remember(live, started, buffering, ready) { alone = live.takeIf { started && !buffering && ready == null } }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val view = io.github.pedrubik2000.kumapie.ui.StreamVideo(p, ready == null, started, buffering, s.frameRate.value, switch)
            remember(view, ready) { aloneView = view.takeIf { ready == null } }
            if (ready != null && view != null) {
                remember(ready) { alone = null; note = null }
                val backend = remember { io.github.pedrubik2000.kumapie.ui.TvMining.backend(context, settings, ready.lang) }
                androidx.compose.runtime.key(ready) { io.github.pedrubik2000.kumapie.ui.ScenePlayer(backend, settings, ready, onClose = ::finish, player = p, onController = { ctl = it }, video = view, jump = io.github.pedrubik2000.kumapie.ui.episodeJump(id, link.getQueryParameter("type") ?: "series") { step, say, failed -> scope.launch { playNext(settings, query(link), p.duration, step, false, failed, say) } }.takeIf { s.keepsPlace }, finale = finale, fix = fix.takeIf { live.source == "jimaku" }) }
                TopNote(note?.takeIf { it == notReady() })
            } else io.github.pedrubik2000.kumapie.ui.AlonePlain(live.line, if (reconnecting) tr("Reconnecting…") else note ?: label, buffering, io.github.pedrubik2000.kumapie.ui.rememberSubtitleGap(p), settings.japaneseFont)
            io.github.pedrubik2000.kumapie.ui.TorrentWait(p, started, remember(link) { waitInfo(link, id, show) }, settings, shown, live.noLines, ::finish, torrent, live, switch.hz, s.step.value) { buffering = it }
            if (live.noLines && ready == null) io.github.pedrubik2000.kumapie.ui.JimakuPick(fix, why, { why = it }, Modifier.align(Alignment.Center))
        }
    }

    private fun wordsFailed(e: Throwable): String {
        if (e is kotlinx.coroutines.CancellationException) throw e
        android.util.Log.w("kumapie", "words failed", e)
        return tr("Words couldn't load (%1\$s). The video plays on.", e.message ?: e.javaClass.simpleName)
    }

    private fun waitInfo(link: Uri, id: String, show: String): io.github.pedrubik2000.kumapie.ui.WaitInfo {
        val settings = Settings(this)
        val hide = io.github.pedrubik2000.kumapie.lang.WaitPick.hideTitle(settings.blurUnwatched, settings.prefs.getStringSet(io.github.pedrubik2000.kumapie.data.StreamKeys.SEEN, emptySet()).orEmpty(), id)
        return io.github.pedrubik2000.kumapie.ui.WaitInfo(
            id, show.ifEmpty { link.getQueryParameter("title").orEmpty() }, io.github.pedrubik2000.kumapie.lang.AloneStream.episodeNumber(id),
            if (hide) "" else link.getQueryParameter("title")?.takeIf { it != show }.orEmpty(), link.getQueryParameter("file").orEmpty(),
            io.github.pedrubik2000.kumapie.data.Backdrops.saved(this, io.github.pedrubik2000.kumapie.data.Addons.titleOf(id)), hide)
    }

    @Composable
    private fun shownLabel(live: LiveLines): String? {
        val label = shiftLabel(live)
        var show by remember { mutableStateOf(false) }
        LaunchedEffect(label) { show = label != null; delay(5000); show = false }
        return label?.takeIf { show }
    }

    private fun shiftLabel(live: LiveLines): String? = when {
        live.source != "jimaku" -> null
        else -> tr("Jimaku's subtitles") + (if (live.offset == 0.0) "" else " · " + "%+.1f s".format(live.offset)) +
            (io.github.pedrubik2000.kumapie.lang.AloneStream.fitNote(live) ?: if (live.offset == live.fitted) tr("fitted") else null).let { if (it == null) "" else " · $it" } + " · ▲▼"
    }


    @Volatile private var nexting = false
    private suspend fun playNext(settings: Settings, query: Map<String, String>, durationMs: Long, delta: Int = 1, ended: Boolean = true, failed: () -> Unit = {}, say: (String) -> Unit) {
        if (nexting) return else nexting = true
        val addons = io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs)
        if (notAnEpisode(durationMs)) settings.prefs.forgetFile(query["id"].orEmpty())
        val next = runCatching { addons.next(query, durationMs, delta, ended) { say(if (delta > 0) tr("Next: episode %1\$d…", it) else tr("Previous: episode %1\$d…", it)) } }
            .getOrElse { nexting = false; failed(); return say(it.message ?: it.toString()) } ?: run { nexting = false; failed(); return }
        chained = true
        startActivity(intent(this, next))
        finish()
    }

    private fun restart(settings: Settings) {
        leaving = true
        Restart.begin()
        setContent { Box(Modifier.fillMaxSize().background(Color.Black)) }
        Restart.now(settings)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(LEAVING, leaving)
    }

    override fun finish() {
        if (leaving) return
        val settings = Settings(this)
        if (!chained && player != null && callingActivity == null && Restart.wanted(settings)) Restart.owed = true
        player?.let { p ->
            val pos = p.currentPosition
            val duration = p.duration.takeIf { it > 0 } ?: 0L
            setResult(RESULT_OK, Intent().putExtra("position", pos.toInt()).putExtra("duration", duration.toInt())
                .putExtra("end_by", if (duration >= EPISODE_MIN_MS && pos >= duration - 2_000) "playback_completion" else "user"))
        }
        super.finish()
    }

    companion object {
        private const val AT = "at"

        fun intent(context: android.content.Context, query: Map<String, String>, at: Double? = null): Intent = Intent(context, StreamActivity::class.java)
            .apply { if (at != null) putExtra(AT, at) }
            .setData(query.entries.fold(Uri.parse("kumapie://watch").buildUpon()) { b, (k, v) -> b.appendQueryParameter(k, v) }.build()).putExtra(Restart.INSIDE, true)

        private const val RESTART = "restart"
        private const val LEAVING = "leaving"
        private val token = java.util.UUID.randomUUID().toString()

        fun restartIntent(context: android.content.Context): Intent = Intent(context, StreamActivity::class.java).putExtra(RESTART, token)

        private fun query(link: Uri) = link.queryParameterNames.associateWith { link.getQueryParameter(it).orEmpty() }
    }
}
