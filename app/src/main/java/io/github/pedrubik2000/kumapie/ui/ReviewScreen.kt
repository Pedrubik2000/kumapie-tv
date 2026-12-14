package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Style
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SrsCard
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ReviewSource
import io.github.pedrubik2000.kumapie.lang.wordRanges
import kotlinx.coroutines.launch

@Composable
internal fun ReviewScreen(source: ReviewSource, api: Discovery, nav: RailNav, lang: String, then: ReviewThen? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<SrsCard>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var i by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val audio = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { audio.release() } }
    fun load() = scope.launch {
        runCatching { source.due() }.onSuccess { cards = it; i = 0; shown = false }.onFailure { error = it.message ?: it.toString() }
    }
    LaunchedEffect(Unit) { load() }
    val card = cards?.getOrNull(i)
    fun play() {
        val a = card?.audio?.takeIf { it.isNotEmpty() } ?: return
        val hub = io.github.pedrubik2000.kumapie.lang.hubMedia(context, a)
        if (hub != null) audio.setMediaSource(androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(
            androidx.media3.datasource.DefaultHttpDataSource.Factory().setDefaultRequestProperties(hub.second)).createMediaSource(MediaItem.fromUri(hub.first)))
        else audio.setMediaItem(MediaItem.fromUri(source.audioUrl(a)))
        audio.prepare()
        audio.play()
    }
    LaunchedEffect(card) { play() }
    var full by remember(card) { mutableStateOf<SrsCard?>(null) }
    LaunchedEffect(card) { full = card?.let { source.details(it) } }
    fun rate(r: Int) {
        val c = card ?: return
        if (busy) return
        busy = true
        scope.launch {
            runCatching { source.rate(c, r) }
                .onSuccess { done++; DueTick.n++; shown = false; if (i + 1 < cards!!.size) i++ else load() }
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
                .onSuccess { DueTick.n++; shown = false; if (i + 1 < cards.orEmpty().size) i++ else load() }
                .onFailure { error = it.message ?: it.toString() }
            busy = false
        }
    }

    TvPage(api, RailAt.REVIEW, nav, null, cards?.let { tr("%1\$d left · %2\$d done", it.size - i, done) }, lang) {
        val home = { takeRailLast(); nav.onHome() }
        Box(Modifier.fillMaxSize().onBackKey(cards != null && card == null && error == null) { home() }, contentAlignment = Alignment.Center) {
            when {
                error != null -> ErrorBox(error!!, onRetry = { error = null; load() }, onSettings = null)
                cards == null -> Text(tr("Loading…"), color = Colors.dim)
                card == null -> if (then != null) StartsIn(then, home) else { val ok = remember { FocusRequester() }
                    LookEmpty(androidx.compose.material.icons.Icons.Default.Style, tr("All done for now"), tr("Hold ↑ on a word while watching to add it here."), tr("Open Continue watching"), home, Modifier.focusRequester(ok))
                    LaunchedEffect(Unit) { ok.focusSoon() } }
                else -> Front(full ?: card, shown, onShow = { shown = true }, onListen = ::play, onRate = ::rate, onDelete = source.delete?.let { { confirm = true } })
            }
        }
        if (confirm) ConfirmDelete(onYes = ::delete, onNo = { confirm = false })
    }
}

@Composable
private fun ConfirmDelete(onYes: () -> Unit, onNo: () -> Unit) {
    val focus = remember { FocusRequester() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onNo, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)).onBackKey(onBack = onNo)) {
            DialogBand {
                Title(tr("Delete this card?"), fontSize = 26.sp)
                Text(tr("It leaves your reviews. Its review history stays in Stats."), color = Colors.dim)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = onYes) { Caps(tr("Delete")) }
                    Button(onClick = onNo, modifier = Modifier.focusRequester(focus)) { Caps(tr("Cancel")) }
                }
            }
        }
        LaunchedEffect(Unit) { focus.focusSoon() }
    }
}

@Composable
private fun Front(card: SrsCard, shown: Boolean, onShow: () -> Unit, onListen: () -> Unit, onRate: (Int) -> Unit, onDelete: (() -> Unit)?) {
    val first = remember(card.word, shown) { FocusRequester() }
    val context = LocalContext.current
    val subtitles = remember { JapaneseFonts.family(Settings(context).japaneseFont) }
    val face = lookFace(card.sentence)
    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            CardPicture(card.image, Modifier.fillMaxWidth().weight(1f, fill = false).padding(bottom = 28.dp))
            Text(marked(card.sentence, card.word), fontSize = 34.sp, lineHeight = 46.sp, color = Colors.text,
                fontFamily = subtitles?.takeIf { face == LookFonts.jpBig } ?: face, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxHeight().width(3.dp).background(Colors.accent))
        Column(Modifier.width(440.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            WordBlock(card, shown, subtitles, Modifier.weight(1f, fill = false).clipToBounds())
            if (shown) RateKeys(first, card.audio.isNotEmpty(), onListen, onRate, onDelete)
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onShow, modifier = Modifier.fillMaxWidth().focusRequester(first)) { Caps(tr("Show")) }
                if (card.audio.isNotEmpty()) Button(onClick = onListen, modifier = Modifier.fillMaxWidth()) { Caps(tr("Listen")) }
                if (onDelete != null) Button(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Caps(tr("Delete card")) }
            }
        }
    }
    LaunchedEffect(card.word, shown) { first.focusSoon() }
}

@Composable
private fun WordBlock(card: SrsCard, shown: Boolean, font: androidx.compose.ui.text.font.FontFamily?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(card.word, fontSize = 48.sp, lineHeight = 56.sp, color = Colors.text, fontFamily = font ?: lookFace(card.word), fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!shown) return@Column
        if (card.reading.isNotEmpty() && (card.reading != card.word || card.pitches.isNotEmpty())) (card.pitches.ifEmpty { listOf(null) }).forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PitchReading(card.reading, p, font, Modifier, 26.sp)
                if (p != null) Text("[$p]", color = Colors.dim, fontSize = 16.sp, fontFamily = LookFonts.mono)
            }
        }
        val all = card.senses.ifEmpty { listOfNotNull(card.meaning.takeIf { it.isNotBlank() && card.sense.isBlank() }) }
        val list = all.take(SENSES)
        if (card.sense.isNotBlank()) Text(card.sense, fontSize = 26.sp, color = Colors.text, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
        list.forEach { s ->
            Text(s, fontSize = if (card.sense.isBlank()) 22.sp else 18.sp, color = if (card.sense.isBlank()) Colors.text else Colors.dim,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (all.size > SENSES) Text(tr("+%d more", all.size - SENSES), color = Colors.dim, fontSize = 14.sp, fontFamily = LookFonts.mono)
    }
}

private const val SENSES = 3
private const val LONG_OK = 1
private val RATE_KEYS = listOf(Key.DirectionLeft, Key.DirectionDown, Key.DirectionRight, Key.DirectionUp)
private val RATE_ARROWS = listOf("←", "↓", "→", "↑")

@Composable
private fun RateKeys(first: FocusRequester, listen: Boolean, onListen: () -> Unit, onRate: (Int) -> Unit, onDelete: (() -> Unit)?) {
    val held = remember { BooleanArray(1) }
    val colors = listOf(Colors.unknown, Colors.ratingHard, Colors.due, Colors.mined)
    Column(Modifier.fillMaxWidth().focusRequester(first).onPreviewKeyEvent { e ->
        val n = RATE_KEYS.indexOf(e.key)
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter
        when {
            ok && e.type == KeyEventType.KeyUp -> { if (held[0]) onDelete?.invoke() else if (listen) onListen(); held[0] = false; true }
            ok && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == LONG_OK && onDelete != null -> { held[0] = true; true }
            e.type != KeyEventType.KeyDown || e.nativeKeyEvent.repeatCount > 0 -> n >= 0 || ok || (onDelete != null && e.key == Key.Menu)
            onDelete != null && e.key == Key.Menu -> { onDelete(); true }
            n >= 0 -> { onRate(n + 1); true }
            ok -> true
            else -> false
        }
    }.focusable(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.forEachIndexed { i, color ->
            Row(Modifier.fillMaxWidth().background(color).padding(horizontal = 18.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(RATE_ARROWS[i], color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 7.dp))
                Caps(tr(RATINGS[i]), color = Color.Black)
            }
        }
        if (listen) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("OK", color = Colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = LookFonts.mono,
                modifier = Modifier.background(block(14)).padding(horizontal = 8.dp, vertical = 3.dp))
            Caps(tr("Listen"), color = Colors.dim)
        }
        if (onDelete != null) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("hold OK"), color = Colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = LookFonts.mono,
                modifier = Modifier.background(block(14)).padding(horizontal = 8.dp, vertical = 3.dp))
            Caps(tr("Delete card"), color = Colors.dim)
        }
    }
}

private fun marked(sentence: String, word: String) = buildAnnotatedString {
    var at = 0
    for (r in wordRanges(sentence, word)) {
        append(sentence.substring(at, r.first))
        withStyle(SpanStyle(color = Colors.accent, fontWeight = FontWeight.Bold)) { append(sentence.substring(r)) }
        at = r.last + 1
    }
    append(sentence.substring(at))
}
