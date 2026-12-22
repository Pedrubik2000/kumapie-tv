package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.statusLabel
import kotlinx.coroutines.launch

val aniListLogins = mutableIntStateOf(0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniListPill(settings: Settings, media: Int?, titleId: String? = null, sync: AniListSync = remember { AniListSync(settings.prefs) }) {
    val login by aniListLogins
    var entry by remember(media, titleId, login) { mutableStateOf<AniList.Entry?>(null) }
    var editing by remember { mutableStateOf(false) }
    val revision = streamRevision(settings.prefs)
    LaunchedEffect(media, titleId, login, revision, editing) {
        if (media != null && !editing) {
            val latest = runCatching { settings.withAniList { t -> titleId?.let { sync.read(t, it).entry } ?: AniList.entry(t, media) } }.getOrNull()
            if (latest != null && latest.updatedAt >= (entry?.updatedAt ?: 0L)) entry = latest
        }
    }
    val e = entry ?: return
    val format = settings.anilistFormat
    val numbers = listOfNotNull(
        if (e.status != null) "${e.progress}" + (e.episodes?.let { "/$it" } ?: "") else null,
        if (e.score > 0) "★ " + AniList.showScore(e.score, format) else null).joinToString(" · ")
    Column(Modifier.clickable { editing = true }) {
        CapsLabel("AniList", color = Colors.dim)
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(statusLabel(e.status, tr("Currently watching")), color = Colors.text, fontSize = 15.sp)
            if (numbers.isNotEmpty()) Text(numbers, color = Colors.text, fontSize = 14.sp, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono)
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Edit, tr("Edit"), tint = Colors.dim, modifier = Modifier.size(18.dp))
        }
    }
    if (editing) AccentSheet({ editing = false }) {
        EntryEditor(settings, media!!, e) { saved -> saved?.let { entry = it }; editing = false }
    }
}

@Composable
fun AniListLogin(settings: Settings) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val login by aniListLogins
    var token by remember(login) { mutableStateOf(settings.anilistToken) }
    if (token.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(tr("✓ AniList: %s", settings.anilist), modifier = Modifier.weight(1f))
        TextCaps(tr("Log out"), { settings.logOutAniList(); token = "" })
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (settings.anilistLoggedOut) tr("AniList stopped accepting your login (it lasts a year): log in again.")
            else tr("Optional: log in with AniList to rate each anime and keep your list up to date as you watch."),
            color = if (settings.anilistLoggedOut) Colors.accent else Colors.dim, fontSize = 14.sp)
        Pill(tr("Log in with AniList"), {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(AniList.loginUrl()))) }
        }, primary = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryEditor(settings: Settings, media: Int, e: AniList.Entry, title: String? = null, onDone: (AniList.Entry?) -> Unit) {
    val format = settings.anilistFormat
    val sync = remember { AniListSync(settings.prefs) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(e.status ?: "CURRENT") }
    var score by remember { mutableStateOf(if (e.score > 0) AniList.showScore(e.score, format) else "") }
    var progress by remember { mutableStateOf(e.progress.toString()) }
    var repeat by remember { mutableStateOf(e.repeat.toString()) }
    var started by remember { mutableStateOf(e.started) }
    var completed by remember { mutableStateOf(e.completed) }
    var said by remember { mutableStateOf<String?>(null) }
    val today = java.time.LocalDate.now().toString()
    val date = Regex("""\d{4}-\d{2}-\d{2}""")
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CapsLabel(title ?: "AniList")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AniList.STATUSES.forEach { s ->
                GlassChip(statusLabel(s, tr("Currently watching")), status == s) {
                    status = s
                    if (s == "COMPLETED") { e.episodes?.let { progress = it.toString() }; if (completed.isEmpty()) completed = today }
                }
            }
        }
        val number = KeyboardOptions(keyboardType = KeyboardType.Number)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BlockField(score, { score = it }, tr("Score (0-%d)", AniList.maxScore(format)),
                keyboardOptions = KeyboardOptions(keyboardType = if (format == "POINT_10_DECIMAL") KeyboardType.Decimal else KeyboardType.Number),
                modifier = Modifier.weight(1f))
            BlockField(progress, { progress = it }, tr("Episodes") + (e.episodes?.let { " / $it" } ?: ""), Modifier.weight(1f), number)
            BlockField(repeat, { repeat = it }, tr("Rewatches"), Modifier.weight(1f), number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BlockField(started, { started = it }, tr("Started on"), Modifier.weight(1f), placeholder = "2026-11-20")
            BlockField(completed, { completed = it }, tr("Finished on"), Modifier.weight(1f), placeholder = "2026-11-20")
        }
        said?.let { Text(it, color = Colors.dim, fontSize = 14.sp) }
        Pill(tr("Save"), onClick = {
            val sc = AniList.parseScore(score, format)
            val p = progress.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it >= 0 }
            val r = repeat.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it >= 0 }
            said = when {
                sc == null -> tr("Score: a number from 0 to %d", AniList.maxScore(format))
                p == null || r == null -> tr("Episodes and rewatches: whole numbers")
                listOf(started, completed).any { it.isNotBlank() && !date.matches(it.trim()) } -> tr("Dates: year-month-day, e.g. %s", today)
                else -> null
            }
            if (said != null) return@Pill
            said = tr("Saving…")
            val next = AniList.Entry(status, sc!!, p!!, r!!, started.trim(), completed.trim(), e.episodes)
            scope.launch {
                runCatching { if (!sync.edit("al:$media", next)) tr("Log in to AniList first") else { sync.flushNow(); sync.refusal("al:$media") ?: tr("Log in to AniList again").takeIf { sync.expired() } } }
                    .onSuccess { if (it == null) onDone(next) else said = it }.onFailure { said = it.message ?: it.toString() }
            }
        }, primary = true, modifier = Modifier.align(androidx.compose.ui.Alignment.End))
    }
}
