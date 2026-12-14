package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.statusLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal var aniListOpen by mutableStateOf(false)

internal fun entryLine(e: AniList.Entry, format: String) = listOfNotNull(statusLabel(e.status),
    e.status?.let { if (e.episodes != null) tr("Ep %1\$d / %2\$d", e.progress, e.episodes) else tr("Ep %d", e.progress) },
    e.score.takeIf { it > 0 }?.let { "★ " + AniList.showScore(it, format) }).joinToString(" · ")


@Composable
fun AniListLine(settings: Settings, titleId: String, modifier: Modifier = Modifier, onProgress: (Int?) -> Unit = {}) {
    val token = settings.anilistToken
    var media by remember(titleId, token) { mutableStateOf<Int?>(if (token.isEmpty()) 0 else null) }
    var entry by remember(titleId, token) { mutableStateOf<AniList.Entry?>(null) }
    LaunchedEffect(entry?.progress) { entry?.progress?.let(onProgress) }
    var tried by remember(titleId, token) { mutableStateOf(false) }
    LaunchedEffect(titleId, token) {
        if (token.isEmpty() || !titleId.startsWith("kitsu:")) return@LaunchedEffect
        media = runCatching { AniList.idOfKitsu(titleId, settings.prefs) }.getOrNull()
        media?.let { m -> entry = runCatching { settings.withAniList { AniList.entry(it, m) } }.getOrNull() }
        tried = true
    }
    DisposableEffect(Unit) { onDispose { aniListOpen = false } }
    val m = media ?: return
    val text = when {
        token.isEmpty() -> tr("Connect AniList")
        entry == null -> if (tried) "AniList" else tr("AniList …")
        else -> entryLine(entry!!, settings.anilistFormat).ifEmpty { "AniList" }
    }
    Box(modifier) {
        Line(text, Look.mono.copy(color = Look.ink), Modifier.clicks { aniListOpen = !aniListOpen }.background(block(6)).padding(horizontal = 12.dp, vertical = 7.dp))
        if (aniListOpen) Popup(alignment = Alignment.TopStart, offset = IntOffset(0, with(LocalDensity.current) { 36.dp.roundToPx() }),
            onDismissRequest = { aniListOpen = false }, properties = PopupProperties(focusable = true)) {
            AniListEditor(settings, m, entry) { entry = it }
        }
    }
}

@Composable
fun AniListEditor(settings: Settings, media: Int, entry: AniList.Entry? = null, scoreOnly: Boolean = false, onSaved: (AniList.Entry) -> Unit = {}) {
    val token = settings.anilistToken
    var loaded by remember(media, token) { mutableStateOf(entry) }
    var failed by remember(media, token) { mutableStateOf<String?>(null) }
    LaunchedEffect(media, token) {
        if (loaded == null && token.isNotEmpty()) runCatching { settings.withAniList { AniList.entry(it, media) } }.onSuccess { loaded = it }.onFailure { failed = it.message ?: "$it" }
    }
    Column(Modifier.width(640.dp).background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }
        .padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Caps("AniList", color = Look.ink, size = 13.sp)
        val e = loaded
        when {
            token.isEmpty() -> Line(tr("Not connected. Log in with AniList in Settings > Accounts to track and rate your shows."), Look.body.copy(color = Look.muted), maxLines = 3)
            e != null -> Fields(settings, media, e, scoreOnly, onSaved)
            failed != null -> Line(failed!!, Look.body.copy(color = Colors.unknown), maxLines = 3)
            else -> Caps(tr("Loading…"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fields(settings: Settings, media: Int, first: AniList.Entry, scoreOnly: Boolean, onSaved: (AniList.Entry) -> Unit) {
    val format = settings.anilistFormat
    var base by remember { mutableStateOf(first) }
    val sync = remember { AniListSync(settings.prefs) }
    var status by remember { mutableStateOf(first.status) }
    var progress by remember { mutableStateOf(first.progress) }
    var score by remember { mutableStateOf(first.score) }
    var said by remember { mutableStateOf<String?>(null) }
    fun dirty() = status != base.status || progress != base.progress || score != base.score
    suspend fun push() {
        val next = base.copy(status = status ?: "CURRENT", progress = progress, score = score,
            completed = if (status == "COMPLETED" && base.completed.isEmpty()) java.time.LocalDate.now().toString() else base.completed)
        said = tr("Saving…")
        runCatching { if (!sync.edit("al:$media", next)) null to tr("Log in to AniList first") else sync.flushNow() to (sync.refusal("al:$media") ?: tr("Log in to AniList again").takeIf { sync.expired() }) }
            .onSuccess { (left, problem) -> said = problem ?: if ((left ?: 0) > 0) tr("Will send when online") else tr("Saved"); if (left != null && problem == null) { base = next; onSaved(next) } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; said = it.message ?: "$it" }
    }
    LaunchedEffect(status, progress, score) {
        if (!dirty()) return@LaunchedEffect
        said = null
        delay(1_500)
        push()
    }
    DisposableEffect(Unit) { onDispose { if (dirty()) kotlinx.coroutines.runBlocking(Dispatchers.IO) { runCatching { push() } } } }
    fun touch() { if (status == null) status = "CURRENT" }
    if (!scoreOnly) {
        Caps(tr("Status"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AniList.STATUSES.forEach { s ->
                Chip(statusLabel(s), status == s) { status = s; if (s == "COMPLETED") first.episodes?.let { progress = it } }
            }
        }
        Caps(tr("Progress"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip("−", false) { if (progress > 0) { progress--; touch() } }
            Line("$progress" + first.episodes?.let { " / $it" }.orEmpty(), Look.mono.copy(color = Look.ink, fontSize = 14.sp))
            Chip("+", false) { if (progress < (first.episodes ?: 9999)) { progress++; touch() } }
        }
    }
    Caps(tr("Score"))
    val max = AniList.maxScore(format)
    if (max <= 10) FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        (0..max).forEach { n -> Chip(if (n == 0) "–" else "$n", score == n.toDouble()) { score = n.toDouble(); touch() } }
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip("−", false) { score = (score - 5).coerceAtLeast(0.0); touch() }
        Line(if (score > 0) AniList.showScore(score, format) else "–", Look.mono.copy(color = Look.ink, fontSize = 14.sp))
        Chip("+", false) { score = (score + 5).coerceAtMost(max.toDouble()); touch() }
    }
    said?.let { Line(it, Look.mono.copy(color = if (it == tr("Saved") || it == tr("Saving…")) Look.accent else Colors.unknown), maxLines = 2) }
}
