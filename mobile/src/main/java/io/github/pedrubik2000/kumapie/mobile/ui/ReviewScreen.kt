package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.SrsCard
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ReviewSource
import io.github.pedrubik2000.kumapie.lang.wordRanges
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(source: ReviewSource, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<SrsCard>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var i by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun load() = scope.launch { runCatching { source.due() }.onSuccess { cards = it; i = 0; shown = false }.onFailure { error = it.message ?: it.toString() } }
    LaunchedEffect(Unit) { load() }
    val card = cards?.getOrNull(i)
    val context = androidx.compose.ui.platform.LocalContext.current
    val audio = remember { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { audio.release() } }
    fun play(uri: String) {
        if (uri.isEmpty()) return
        audio.setMediaItem(androidx.media3.common.MediaItem.fromUri(source.audioUrl(uri)))
        audio.prepare()
        audio.play()
    }
    LaunchedEffect(card?.id) { card?.audio?.takeIf { it.isNotEmpty() }?.let(::play) }
    var full by remember(card) { mutableStateOf<SrsCard?>(null) }
    LaunchedEffect(card) { full = card?.let { source.details(it) } }
    fun rate(r: Int) {
        val c = card ?: return
        if (busy) return
        busy = true
        scope.launch {
            runCatching { source.rate(c, r) }
                .onSuccess { done++; if (i + 1 < cards!!.size) { i++; shown = false } else load() }
                .onFailure { error = it.message ?: it.toString() }
            busy = false
        }
    }
    fun delete() {
        val c = card ?: return
        confirm = false
        if (busy) return
        busy = true
        scope.launch {
            runCatching { source.delete?.invoke(c) }
                .onSuccess { shown = false; if (i + 1 < cards.orEmpty().size) i++ else load() }
                .onFailure { error = it.message ?: it.toString() }
            busy = false
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(tr("Delete this card?")) }, text = { Text(tr("It leaves your reviews. Its review history stays in Stats.")) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = ::delete) { Text(tr("Delete")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text(tr("Cancel")) } })
    Scaffold(containerColor = Color.Black, topBar = {
        LookTopBar(tr("Review"), trailing = cards?.let { tr("%1\$d left · %2\$d done", it.size - i, done) }.orEmpty())
    }, bottomBar = {
        LookButton(onDone, Modifier.fillMaxWidth().navigationBarsPadding().padding(18.dp), primary = true) { Text(tr("Done"), Modifier.weight(1f), textAlign = TextAlign.Center) }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(18.dp), contentAlignment = Alignment.Center) {
            when {
                error != null -> Text(error!!, color = Colors.unknown, textAlign = TextAlign.Center)
                cards == null -> CircularProgressIndicator()
                card == null -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CapsLabel(tr("All done for now"), color = Colors.text)
                    Text(tr("Add words while watching: tap one, then Mine."), color = Colors.dim, fontSize = 14.sp)
                }
                else -> ReviewCard(full ?: card, shown, { shown = true }, { play(card.audio) }, ::rate, source.delete?.let { { confirm = true } })
            }
        }
    }
}
