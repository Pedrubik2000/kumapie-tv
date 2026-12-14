package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kumahub.srs.Srs

var dueNow by mutableIntStateOf(0)

private val RUBY = Regex("[\\u4e00-\\u9fff\\u3400-\\u4dbf々]+\\[([^\\]]*)]")
private val TAGS = Regex("<[^>]*>")
private val BRACKET = Regex("\\[[^\\]]*]")

private fun plainWord(w: String) = w.replace(BRACKET, "").replace(" ", "")
private fun reading(w: String) = w.replace(RUBY, "$1").replace(" ", "")

private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")
private fun text(s: String) = unescape(s.replace(Regex("<br\\s*/?>"), "\n").replace(TAGS, "")).trim()

private fun marked(html: String, hot: androidx.compose.ui.graphics.Color) = buildAnnotatedString {
    val parts = Regex("<b>(.*?)</b>").split(html.replace(Regex("<(?!/?b>)[^>]*>"), "")).map(::unescape)
    val bolds = Regex("<b>(.*?)</b>").findAll(html.replace(Regex("<(?!/?b>)[^>]*>"), "")).map { unescape(it.groupValues[1].replace(BRACKET, "")) }.toList()
    parts.forEachIndexed { n, p ->
        append(p)
        bolds.getOrNull(n)?.let { withStyle(SpanStyle(color = hot, fontWeight = FontWeight.Bold)) { append(it) } }
    }
}

private val sound by lazy { Vlc.factory.mediaPlayers().newMediaPlayer() }

private fun play(card: Srs.Card?) { card?.let { Store.audio(it.fields) }?.let { sound.media().play(it.absolutePath) } }

private fun notes(fields: String) = runCatching { text(org.json.JSONObject(fields).optString("Notes")) }.getOrDefault("")

@Composable
fun ReviewScreen() {
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<Srs.Card>?>(null) }
    var i by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    suspend fun load() {
        error = null
        runCatching { withContext(Dispatchers.IO) { Store.own.due() } }
            .onSuccess { cards = it; dueNow = it.size; i = 0; shown = false }
            .onFailure { error = it.message ?: "$it" }
    }
    LaunchedEffect(Unit) { load() }
    val card = cards?.getOrNull(i)
    fun rate(r: Int) {
        val c = card ?: return
        if (!shown) return
        shown = false
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Store.own.rate(c.id, r) } }.onSuccess {
                done++; dueNow = (dueNow - 1).coerceAtLeast(0)
                if (i + 1 < cards!!.size) i++ else load()
            }.onFailure { shown = true; error = it.message ?: "$it" }
        }
    }
    fun undo() {
        if (done == 0) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Store.own.undo() } }.onSuccess { if (it) done--; load() }.onFailure { error = it.message ?: "$it" }
        }
    }
    fun delete() {
        val c = card ?: return
        confirm = false
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { CardRemoval.deleteCard(c.id) } }.onSuccess { load() }.onFailure { error = it.message ?: "$it" }
        }
    }
    DisposableEffect(card?.id, shown, done, confirm) {
        keys = { e ->
            if (e.type != KeyEventType.KeyDown) false else if (confirm) { if (e.key == Key.Escape) confirm = false; true } else when (e.key) {
                Key.Spacebar, Key.Enter -> { if (card != null && !shown) { shown = true; play(card) } else if (shown) rate(3); true }
                Key.R -> { play(card); true }
                Key.One -> { rate(1); true }
                Key.Two -> { rate(2); true }
                Key.Three -> { rate(3); true }
                Key.Four -> { rate(4); true }
                Key.Z -> { undo(); true }
                else -> false
            }
        }
        onDispose { keys = null }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(tr("Review"), Look.mincho(26.sp))
            cards?.takeIf { it.isNotEmpty() }?.let { Caps(tr("%1\$d left · %2\$d done", it.size - i, done), Modifier.weight(1f), size = 12.sp) }
            if (done > 0) Button(tr("Undo"), icon = "Z") { undo() }
            if (card != null && !confirm) Button(tr("Delete card")) { confirm = true }
        }
        androidx.compose.foundation.layout.Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Line(error!!, Look.body.copy(color = Look.muted))
                    Button(tr("Try again"), primary = true) { scope.launch { load() } }
                }
                cards == null -> Caps(tr("Loading…"))
                confirm -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Line(tr("Delete this card?"), Look.mincho(34.sp))
                    Line(tr("It leaves your reviews. Its review history stays in Stats."), Look.body.copy(color = Look.muted))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(tr("Cancel")) { confirm = false }
                        Button(tr("Delete"), primary = true) { delete() }
                    }
                }
                card == null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Line(tr("Nothing to review"), Look.mincho(34.sp))
                    Line(tr("Mine a word while watching: tap it, then Mine."), Look.body.copy(color = Look.muted))
                }
                else -> Card(card, shown, onShow = { shown = true; play(card) }, onPlay = { play(card) }, onRate = ::rate)
            }
        }
    }
}

@Composable
private fun Card(card: Srs.Card, shown: Boolean, onShow: () -> Unit, onPlay: () -> Unit, onRate: (Int) -> Unit) {
    val picture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, card.id) {
        value = withContext(Dispatchers.IO) { Store.picture(card.fields)?.let { f -> runCatching { org.jetbrains.skia.Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap() }.getOrNull() } }
    }
    val hasAudio = androidx.compose.runtime.remember(card.id) { Store.audio(card.fields) != null }
    Column(Modifier.widthIn(max = 880.dp).clicksIf(!shown, onShow), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Caps(if (card.due == null) tr("New") else tr("Review"), size = 11.sp)
        picture?.let { androidx.compose.foundation.Image(it, null, Modifier.height(320.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
        BasicText(plainWord(card.word), style = Look.mincho(96.sp))
        if (shown) Line(reading(card.word), Look.mincho(26.sp, Look.accent))
        BasicText(marked(card.sentence, Look.accent), style = Look.body.copy(fontSize = 24.sp, textAlign = TextAlign.Center, lineHeight = 36.sp))
        if (shown) {
            Line(text(card.meaning), Look.body.copy(fontSize = 20.sp, textAlign = TextAlign.Center), maxLines = 6)
            notes(card.fields).takeIf { it.isNotEmpty() }?.let { Line(it, Look.body.copy(color = Look.muted, textAlign = TextAlign.Center), maxLines = 3) }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasAudio) Button(tr("Play"), icon = "R", onClick = onPlay)
                listOf(tr("Again"), tr("Hard"), tr("Good"), tr("Easy")).forEachIndexed { n, l -> Button(l, primary = n == 2, icon = "${n + 1}") { onRate(n + 1) } }
            }
        } else Button(tr("Show answer"), primary = true, icon = "␣", modifier = Modifier.padding(top = 14.dp)) { onShow() }
    }
}

@Composable
private fun Modifier.clicksIf(on: Boolean, f: () -> Unit) = if (on) clicks(f) else this
