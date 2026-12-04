package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.StreamActivity
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.StreamFacts
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.streamFacts
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun TitleSide(api: Discovery, page: TitlePage, focus: TitleFocus, onSettings: (() -> Unit)?, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val pick = page.picking
    Box(modifier.focusProperties {
        onExit = { if (requestedFocusDirection == FocusDirection.Left && page.meta != null) { cancelFocusChange(); focus.main.requestFocus() } }
    }.focusGroup()) {
        when {
            page.error != null -> TitleError(page.error.orEmpty(), onRetry = { scope.launch { page.retry() } }, onSettings = onSettings, server = api is Api,
                settingsLabel = tr("Addons in Settings"), hint = tr("Add or fix an addon in Settings, then try again.").takeIf { page.error == tr("None of your addons knows this title") })
            page.meta == null -> Text(tr("Loading…"), color = Colors.dim, fontFamily = LookFonts.ui)
            pick != null -> PickFiles(api, page, pick)
        }
    }
}

@Composable
private fun TitleError(message: String, onRetry: () -> Unit, onSettings: (() -> Unit)?, server: Boolean, settingsLabel: String, hint: String?) {
    val retry = remember { FocusRequester() }
    Column(Modifier.widthIn(max = 620.dp).background(block(6)).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("✕", color = Colors.unknown, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(end = 12.dp).clearAndSetSemantics {})
            Text(if (hint != null) message else if (server) tr("Can't reach the dojo server") else tr("That didn't work"), color = Colors.text, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, fontFamily = LookFonts.ui, maxLines = 2)
        }
        Text(hint ?: if (server) plainError(message) else message, color = Colors.dim, fontSize = 15.sp, fontFamily = LookFonts.ui, modifier = Modifier.padding(top = 8.dp))
        if (server) Text(tr("Is the PC on, and Tailscale connected on the TV?"), color = Colors.dim, fontSize = 15.sp, fontFamily = LookFonts.ui)
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(retry)) { Caps(tr("Try again")) }
            if (onSettings != null) Button(onClick = onSettings) { Caps(settingsLabel) }
        }
    }
    LaunchedEffect(Unit) { runCatching { retry.requestFocus() } }
}

@Composable
private fun PickFiles(api: Discovery, page: TitlePage, pick: Pair<String, String>) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val rows = remember(page.files) { page.files?.let { page.fileRows(it) } }
    val place by produceState<String?>(null, page.title.id) {
        val prefs = io.github.pedrubik2000.kumapie.data.Settings(context).prefs
        val progress = withContext(Dispatchers.Default) { io.github.pedrubik2000.kumapie.lang.Progress.of(context) }
        value = progress.readPlaceFor(listOf(page.title.name, page.title.nameJa), prefs, anime = { io.github.pedrubik2000.kumapie.data.AniList.idOfKitsu(page.title.id, prefs) })
    }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Caps(pick.second.removePrefix(page.title.name).trim().toIntOrNull()?.let { tr("Episode %1\$d", it) } ?: pick.second, color = Colors.text, fontSize = 20.sp)
            val count = rows?.size ?: 0
            if (count > 0) Text(if (count == 1) tr("1 file") else tr("%1\$d files", count), color = Arcade.accent, fontFamily = LookFonts.mono, fontSize = 14.sp)
            val status = when {
                rows == null -> if (api is Api) tr("Asking Torrentio…") else tr("Asking your addons…")
                rows.isEmpty() -> tr("No files found for this")
                else -> null
            }
            status?.let { Text(it, color = Colors.dim, fontFamily = LookFonts.ui, fontSize = 14.sp) }
            place?.let { p -> Box(Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) { Text(androidx.compose.ui.text.buildAnnotatedString {
                p.split(" · ").forEachIndexed { i, s -> if (i > 0) append(" · "); if (i == 1) withStyle(androidx.compose.ui.text.SpanStyle(color = Colors.text)) { append(s) } else append(s) }
            }, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, maxLines = 1, textAlign = TextAlign.End,
                modifier = Modifier.background(Colors.background.copy(alpha = 0.75f)).padding(horizontal = 10.dp, vertical = 4.dp)) } }
        }
        if (!rows.isNullOrEmpty()) {
            val list = rememberLazyListState()
            LazyColumn(state = list, modifier = Modifier.padding(top = 12.dp)) {
                itemsIndexed(rows) { i, r ->
                    FileLine(i, r, { scope.launch { list.animateScrollToItem(0) } }) { scope.launch { context.startActivity(StreamActivity.intent(context, page.pick(pick, r.f))) } }
                }
            }
        }
    }
}

private class FileRow(val f: JSONObject, val facts: StreamFacts, val missing: List<String>)

private fun TitlePage.fileRows(files: List<JSONObject>): List<FileRow> {
    val rows = files.map { f -> FileRow(f, streamFacts(f.optString("label"), f.optString("about"), f.optString("file"), if (f.has("now")) f.optBoolean("now") else null), missing(f)) }.groupBy { it.facts.instant }
    return listOf(true, false, null).flatMap { k -> rows[k].orEmpty().sortedBy { it.missing.isNotEmpty() } }
}

@Composable
private fun FileLine(at: Int, r: FileRow, onFirstFocus: () -> Unit, onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    val facts = r.facts
    val peers = facts.seeders?.let { if (it == 1) tr("1 peer") else tr("%d peers", it) }
    val state = when (facts.instant) { true -> tr("Instant"); false -> tr("Download first"); null -> peers }
    val meta = listOfNotNull(facts.size.ifEmpty { null }, facts.quality.ifEmpty { null }, peers.takeIf { facts.instant != null }, facts.site.ifEmpty { null }).joinToString(" · ")
    LookRow(at, facts.title + facts.tags.joinToString("") { " · $it" }, meta, state,
        modifier = if (at == 0) Modifier.focusRequester(focus).onFocusChanged { if (it.isFocused) onFirstFocus() } else Modifier,
        warn = r.missing.takeIf { it.isNotEmpty() }?.let { tr("May not play here: %1\$s", it.joinToString(", ")) }, extra = facts.file, onClick = onClick)
    if (at == 0) LaunchedEffect(Unit) { focus.focusSoon() }
}
