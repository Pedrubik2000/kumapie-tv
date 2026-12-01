package io.github.pedrubik2000.kumapie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.tv.material3.ButtonDefaults
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.WaitWords
import io.github.pedrubik2000.kumapie.torrent.TorrentEngine
import io.github.pedrubik2000.kumapie.torrent.TorrentPhase
import io.github.pedrubik2000.kumapie.torrent.TorrentStatus
import io.github.pedrubik2000.kumapie.torrent.WaitText
import io.github.pedrubik2000.kumapie.torrent.waitText

data class WaitInfo(val id: String, val show: String, val number: Int?, val episode: String, val release: String, val backdrop: String?, val noSpoilers: Boolean = false)

private const val FOCUS_DELAY_MS = 200L

@Composable
internal fun rememberStarted(player: Player, torrent: Boolean): Boolean {
    var started by remember(player) { mutableStateOf(!torrent || player.playbackState == Player.STATE_READY) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) started = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return started
}

@Composable
private fun rememberPlayerState(player: Player): Int {
    var state by remember(player) { mutableIntStateOf(player.playbackState) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                state = playbackState
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return state
}

@Composable
internal fun TorrentWait(
    player: Player, started: Boolean, info: WaitInfo, settings: Settings, episode: EpisodeDetail?, noLines: Boolean, onBack: () -> Unit,
    torrent: Boolean = true, live: io.github.pedrubik2000.kumapie.player.LiveLines? = null, switching: Float? = null, prep: String? = null, onBuffering: (Boolean) -> Unit = {},
) {
    val extras = rememberWaitExtras(info, settings, episode)
    val state = rememberPlayerState(player)
    val buffering = state == Player.STATE_BUFFERING
    val status = (if (torrent && (!started || buffering)) TorrentEngine.status.collectAsState().value else null) ?: TorrentStatus()
    val words = rememberWaitWords(episode, settings, info.noSpoilers || started)
    val similar = rememberSimilar(settings, info, info.noSpoilers, !started)
    val showBuffer = started && buffering && torrent
    LaunchedEffect(showBuffer) { onBuffering(showBuffer) }
    if (!started) {
        BackHandler(onBack = onBack)
        val step = when {
            switching != null -> tr("Setting the TV to %s Hz…", "%.3f".format(java.util.Locale.ROOT, switching).trimEnd('0').trimEnd('.'))
            state != Player.STATE_READY -> tr("Opening the video…")
            live == null || live.lines.isEmpty() -> tr("Finding the Japanese subtitles…")
            live.waitingFit -> tr("Fitting the subtitles…")
            prep != null -> prep
            else -> live.fitted?.let { tr("Subtitles fitted %s · colouring the words…", "%+.1f s".format(it)) } ?: tr("Colouring the words…")
        }
        WaitScreen(info, status, words, similar, noLines, onBack, if (torrent && state != Player.STATE_READY) waitText(status) else io.github.pedrubik2000.kumapie.torrent.gettingReadyText(step), extras)
    } else if (showBuffer) {
        BufferingOverlay(status, if (info.noSpoilers) "" else info.release)
    }
}

@Composable
private fun WaitScreen(info: WaitInfo, status: TorrentStatus, words: WaitWords?, similar: SimilarState, noLines: Boolean, onBack: () -> Unit, text: WaitText, extras: WaitExtras?) {
    val last = extras?.takeIf { words == null && it.rows.isNotEmpty() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(text.failed) { if (!text.failed) focus.requestFocus() }
    similar.root = focus
    val pick = similar.current.takeIf { last == null }
    val extra = last ?: extras?.takeIf { words == null && it.total != null && !info.noSpoilers }
    val keys = Modifier.onKeyEvent {
        val down = it.type == KeyEventType.KeyDown
        when {
            !info.noSpoilers || pick == null -> false
            it.pressedNext() -> { similar.next(); true }
            down && it.key == Key.DirectionDown && similar.canAdd -> runCatching { similar.button.requestFocus() }.isSuccess
            else -> false
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).then(keys).focusRequester(focus).focusable(!text.failed)) {
        WaitBackdrop(info.backdrop)
        if (info.noSpoilers && extra == null && pick != null && !text.failed) {
            Box(Modifier.fillMaxHeight().width(WAIT_LEFT)) { SimilarPage(similar, pick, info, status, text) }
            return@Box
        }
        Column(Modifier.fillMaxHeight().width(WAIT_LEFT).padding(start = PAGE_SIDE, bottom = 32.dp)) {
            WaitLeft(info, status, text, Modifier, onBack)
            if (extra != null || !info.noSpoilers) {
                Spacer(Modifier.height(24.dp))
                if (extra != null) WhilePanel(extra, info.number, Modifier.fillMaxWidth().weight(1f, fill = false))
                else WordsPanel(info.number, words, noLines, Modifier.fillMaxWidth().weight(1f, fill = false))
            }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = PAGE_SIDE, bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            KeyCap("BACK")
            Text(tr("Cancel"), color = Colors.dim, fontSize = 16.sp)
        }
    }
}

internal val PAGE_SIDE = 56.dp
private val WAIT_LEFT = 560.dp

@Composable
private fun BoxScope.WaitBackdrop(image: String?) {
    image ?: return
    Box(Modifier.fillMaxHeight().fillMaxWidth(BACKDROP_WIDTH).align(Alignment.CenterEnd)) {
        coil3.compose.AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black, 0.35f to Color.Black.copy(alpha = 0.55f), 0.7f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.75f to Color.Transparent, 1f to Color.Black)))
    }
}

private const val BACKDROP_WIDTH = 0.62f

@Composable
internal fun PrimaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Button(onClick = onClick,
        colors = ButtonDefaults.colors(containerColor = Arcade.accent, contentColor = Color.Black, focusedContainerColor = Arcade.accent,
            focusedContentColor = Color.Black, pressedContainerColor = Arcade.accent, pressedContentColor = Color.Black),
        modifier = modifier.onFocusChanged { focused = it.isFocused }.drawWithContent {
            drawContent()
            if (focused) drawRect(Color.Black, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
        }) { content() }
}

@Composable
private fun WaitLeft(info: WaitInfo, status: TorrentStatus, text: WaitText, modifier: Modifier, onBack: () -> Unit) {
    Column(modifier.padding(top = 96.dp).widthIn(max = 520.dp)) {
        WaitHeader(info, text)
        if (text.failed) WaitFailure(text, onBack) else WaitProgress(status, text)
        if (info.release.isNotEmpty() && !info.noSpoilers) Text(info.release, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun WaitHeader(info: WaitInfo, text: WaitText) {
    Caps(text.label, color = Arcade.accent, fontSize = 13.sp, mono = true)
    Text(info.show, color = Colors.text, fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, fontFamily = lookFace(info.show), maxLines = 2,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    val line = listOfNotNull(info.number?.let { tr("Episode %d", it) }, info.episode.takeIf { it.isNotBlank() }).joinToString(" · ")
    if (line.isNotEmpty()) Text(line, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
}

private fun peersLine(status: TorrentStatus, text: WaitText): String = when {
    status.peers <= 0 -> text.headline
    status.peers == 1 -> tr("1 peer found") + " · " + tr("looking for more")
    else -> tr("%d peers found", status.peers) + " · " + tr("looking for more")
}
@Composable
internal fun WaitProgress(status: TorrentStatus, text: WaitText) {
    val finding = status.phase == TorrentPhase.PEERS
    if (!finding) ProgressBar(status.percent / 100f, Modifier.fillMaxWidth().padding(top = 20.dp))
    val line = if (finding) peersLine(status, text) else text.headline + text.detail.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
    Text(line, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
    Text(text.stats.ifEmpty { text.hint }, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun WaitFailure(text: WaitText, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_DELAY_MS)
        runCatching { focus.requestFocus() }
    }
    val detail = text.detail.takeIf { it.isNotEmpty() && !it.startsWith(text.headline) && it != text.headline }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(text.headline, color = Colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (detail != null) Text(detail, color = Colors.dim, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
        PrimaryButton(onBack, Modifier.padding(top = 20.dp).focusRequester(focus)) { Caps(tr("Other releases")) }
    }
}
