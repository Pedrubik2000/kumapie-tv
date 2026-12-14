package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.ColourSample
import io.github.pedrubik2000.kumapie.ui.JapaneseFonts
import io.github.pedrubik2000.kumapie.ui.SubtitleSample
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.subtitleStyleRows
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SubtitlePage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    DisposableEffect(Unit) {
        keys = { e -> (e.type == KeyEventType.KeyDown && e.key == Key.Escape).also { if (it) { if (fullScreen) toggleFullscreen() else onBack() } } }
        onDispose { keys = null }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Line("‹ " + tr("Settings") + " › $title", Look.mono, Modifier.clicks(onBack).padding(bottom = 14.dp))
        content()
    }
}

@Composable
fun SubtitleStyleLinkRow(settings: Settings, onOpen: () -> Unit) =
    Choice(tr("Subtitle style"), tr("Font, size, edge and position"), settings.subtitleStyle.summary(JapaneseFonts.label(settings.japaneseFont)) + "  ›", onOpen)

@Composable
fun WordColouringLinkRow(settings: Settings, onOpen: () -> Unit) =
    Choice(tr("Word colouring"), if (settings.plainWords) tr("Off: plain subtitles") else tr("On: colours by what you know"), "›", onOpen)

@Composable
fun SubtitleStylePage(settings: Settings, onBack: () -> Unit) = SubtitlePage(tr("Subtitle style"), onBack) {
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { delay(3_000); note = null } }
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(block(6)), contentAlignment = Alignment.Center) {
        SubtitleSample(settings, tv = false, Modifier.padding(vertical = 24.dp))
    }
    subtitleStyleRows(settings, tv = false, english = true).forEach { r ->
        r.group?.let { Caps(it, Modifier.padding(top = 12.dp, bottom = 4.dp)) }
        Row(Modifier.fillMaxWidth().background(block(6)).clicks { r.step(1, true) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(r.label, Look.body.copy(fontSize = 16.sp), Modifier.weight(1f))
            Line("‹", Look.body.copy(color = Look.muted, fontSize = 22.sp), Modifier.clicks { r.step(-1, false) }.padding(horizontal = 14.dp, vertical = 12.dp))
            Line(r.value, Look.mono.copy(color = Look.ink, fontSize = 13.sp))
            Line("›", Look.body.copy(color = Look.muted, fontSize = 22.sp), Modifier.clicks { r.step(1, false) }.padding(horizontal = 14.dp, vertical = 12.dp))
        }
    }
    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Button(tr("Reset subtitle style")) { settings.resetSubtitleStyle(); note = tr("Back to default") }
        note?.let { Line(it, Look.mono) }
    }
}

@Volatile internal var subsSearching = false

@Composable
internal fun SubsProblem(settings: Settings, pick: StreamPick, show: String, file: String, why: String, cancel: () -> Unit, retry: () -> Unit, without: () -> Unit, use: (Pair<String, String>) -> Unit) {
    var list by remember(pick) { mutableStateOf<Result<List<Pair<String, String>>>?>(null) }
    var picking by remember(pick) { mutableStateOf(false) }
    LaunchedEffect(picking) {
        if (picking && list == null) list = try {
            Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.github.pedrubik2000.kumapie.data.Jimaku.files(settings.jimakuKey, show, null, pick.episode.substringAfterLast(':').toIntOrNull(), file, pick.episode, settings.prefs)
            })
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val fix = remember(pick) { io.github.pedrubik2000.kumapie.player.JimakuFix(null, settings.prefs, show, pick.episode.substringAfterLast(':').toIntOrNull(), file, pick.episode) }
    var query by remember(pick) { mutableStateOf<String?>(null) }
    DisposableEffect(query != null) { subsSearching = query != null; onDispose { subsSearching = false } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var note by remember(pick) { mutableStateOf<String?>(null) }
    ErrorBand(tr("Subtitles"), tr("No Japanese subtitles"), why, cancel, retry, above = {
        query?.let { q ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.text.BasicTextField(q, { query = it }, Modifier.widthIn(min = 300.dp, max = 420.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
                    singleLine = true, textStyle = Look.body, cursorBrush = androidx.compose.ui.graphics.SolidColor(Look.accent))
                Button(tr("Search")) { scope.launch { note = fix.search(q) } }
            }
            (note ?: tr("Asking Jimaku…").takeIf { fix.busy })?.let { Line(it, Look.mono, maxLines = 2) }
            fix.entries?.forEach { e ->
                Line(e.second + "  " + e.third, Look.mono.copy(color = Look.ink, fontSize = 13.sp),
                    Modifier.fillMaxWidth().background(block(6)).clicks { scope.launch { note = fix.useEntry(e.first); if (note == null) retry() } }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
        }
        if (picking) when (val l = list) {
            null -> Line(tr("Asking Jimaku…"), Look.mono)
            else -> l.fold({ files ->
                if (files.isEmpty()) Line(tr("Jimaku has no files for %s", show), Look.mono, maxLines = 2)
                else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(files.size) { i ->
                        Line(files[i].first, Look.mono.copy(color = Look.ink, fontSize = 13.sp),
                            Modifier.fillMaxWidth().background(if (i % 2 == 0) block(6) else androidx.compose.ui.graphics.Color.Transparent).clicks { use(files[i]) }.padding(horizontal = 10.dp, vertical = 8.dp), maxLines = 2)
                    }
                }
            }, { Line(it.message ?: "$it", Look.body.copy(color = Look.muted, fontSize = 13.sp), maxLines = 3) })
        }
    }) {
        Button(tr("Play without subtitles"), onClick = without)
        Button(tr("Pick a subtitle")) { picking = !picking }
        Button(tr("Search Jimaku…")) { query = show; scope.launch { note = fix.search(show) } }
    }
}

@Composable
fun WordColouringPage(settings: Settings, onBack: () -> Unit) = SubtitlePage(tr("Word colouring"), onBack) {
    var on by remember { mutableStateOf(!settings.plainWords) }
    Line(tr("Colour words in the subtitles by what you know, so new words stand out while you watch."), Look.body.copy(color = Look.muted, fontSize = 14.sp),
        Modifier.padding(bottom = 10.dp), maxLines = 2)
    Choice(tr("Colour words in subtitles"), tr("Off: plain subtitles"), if (on) tr("On") else tr("Off")) { on = !on; settings.plainWords = !on }
    Column(Modifier.fillMaxWidth().background(block(6)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        BasicText(ColourSample.line(on), Modifier.fillMaxWidth(), Look.body.copy(fontSize = 26.sp, textAlign = TextAlign.Center))
        if (on) ColourSample.legend().forEach { (colour, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).background(colour))
                Line(label, Look.body.copy(fontSize = 14.sp))
            }
        }
    }
    if (on) Line(tr("kumapie's own cards always count (known = card reviewed once)."), Look.mono, Modifier.padding(top = 8.dp), maxLines = 2)
    if (on) KnownWordsRows(settings)
}
