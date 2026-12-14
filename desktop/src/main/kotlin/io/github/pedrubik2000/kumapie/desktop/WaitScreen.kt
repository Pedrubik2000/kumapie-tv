package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

enum class Stage(private val text: () -> String) {
    SOURCES({ tr("Finding sources") }), TORRENT({ tr("Starting the torrent") }), SUBS({ tr("Japanese subtitles from Jimaku") }), WORDS({ tr("Splitting words") });
    val label get() = text()
}

class Wait(first: List<Stage>) {
    var stages by mutableStateOf(first)
        private set
    var at by mutableStateOf(first.first())
        private set
    var torrent by mutableFloatStateOf(0f)
        private set
    var failed by mutableStateOf<Stage?>(null)
    var note by mutableStateOf<String?>(null)
    val detail = mutableStateMapOf<Stage, String>()

    fun reach(s: Stage, text: String? = null) {
        if (s !in stages) stages = (stages + s).sorted()
        at = s
        text?.let { detail[s] = it }
    }

    fun torrentStep(s: String) {
        Regex("(\\d+)%").find(s)?.let { torrent = it.groupValues[1].toInt() / 100f }
        detail[Stage.TORRENT] = s.substringAfter(" · ", s)
    }
}

@Composable
private fun Segment(stage: Stage, wait: Wait, modifier: Modifier) {
    val done = wait.stages.indexOf(stage) < wait.stages.indexOf(wait.at)
    val bad = wait.failed == stage
    val active = stage == wait.at && !bad
    val pulse by rememberInfiniteTransition().animateFloat(0.15f, 0.85f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val fill by animateFloatAsState(when { done -> 1f; active && stage == Stage.TORRENT && wait.torrent > 0f -> wait.torrent; active -> pulse; else -> 0f }, tween(300, easing = FastOutSlowInEasing))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (bad) Box(Modifier.fillMaxWidth().height(3.dp).background(Colors.unknown)) else Progress(fill, Modifier.fillMaxWidth())
        val mark = if (done) "✓ " else if (bad) "✕ " else ""
        val pct = if (active && stage == Stage.TORRENT && wait.torrent > 0f) " · ${(wait.torrent * 100).toInt()}%" else ""
        Line(mark + stage.label + pct, Look.body.copy(color = if (bad) Colors.unknown else if (done || active) Look.ink else Look.muted, fontSize = 14.sp))
        wait.detail[stage]?.takeIf { done || active || bad }?.let { Line(it, Look.mono.copy(fontSize = 11.sp)) }
    }
}

@Composable
fun WaitScreen(title: Found, number: Int?, wait: Wait, onCancel: () -> Unit, band: (@Composable () -> Unit)?) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        UrlImage(title.background.ifEmpty { title.poster }, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)))
        Row(Modifier.padding(24.dp).clicks(onCancel).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Line("✕", Look.body.copy(fontSize = 16.sp))
            Caps(tr("Cancel"), color = Look.ink, size = 12.sp)
        }
        Column(Modifier.align(Alignment.Center).widthIn(max = 1280.dp).fillMaxWidth(0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
            Caps(if (number != null) tr("Getting episode %d ready", number) else tr("Getting it ready"), color = Look.accent, size = 12.sp)
            Line(title.shownName, Look.mincho(56.sp), Modifier.padding(top = 10.dp), maxLines = 2)
            number?.let { Line(tr("Episode %d", it), Look.mono.copy(color = Look.ink, fontSize = 14.sp), Modifier.padding(top = 10.dp)) }
            Row(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                wait.stages.forEach { Segment(it, wait, Modifier.weight(1f)) }
            }
            if (band == null) Row(Modifier.padding(top = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(tr("Cancel"), onClick = onCancel)
                Tag("Esc", block(14), ink = Look.ink)
            }
            wait.note?.takeIf { band == null }?.let { Line(it, Look.mono, Modifier.padding(top = 18.dp), maxLines = 2) }
        }
        AnimatedVisibility(band != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(260))) {
            band?.invoke()
        }
    }
}

@Composable
fun ErrorBand(category: String, title: String, why: String, onCancel: () -> Unit, retry: () -> Unit, above: @Composable () -> Unit = {}, extra: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(size.width, 3.dp.toPx())) }
        .padding(horizontal = 48.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caps(category, color = Colors.unknown, size = 12.sp)
        Line(title, Look.body.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold))
        Line(why, Look.body.copy(color = Look.muted, fontSize = 15.sp), maxLines = 2)
        above()
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            Button(tr("Cancel"), onClick = onCancel)
            extra()
            Button(tr("Try again"), primary = true, onClick = retry)
            Tag("Enter", block(14), ink = Look.ink)
            Line(tr("try again"), Look.mono)
        }
    }
}
