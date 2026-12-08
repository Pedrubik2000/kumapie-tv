package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay

private const val COMMIT_AFTER_MS = 1_500L

internal enum class AniPhase { LOADING, FAILED, LOGGED_OUT, READY }

internal class CardData(val status: String?, val score: Double, val progress: Int, val episodes: Int?, val average: Int)

internal class AniState(val phase: AniPhase, val data: CardData?, val format: String, val mine: io.github.pedrubik2000.kumapie.data.Mine?, val busy: Boolean = false, val retry: () -> Unit = {})

@Composable
internal fun AniListCard(state: AniState, edits: TitleEdits, finished: Boolean, next: Int?, focus: TitleFocus, modifier: Modifier,
                         sync: AniListSync.SyncState = AniListSync.SyncState.NONE) {
    val data = state.data
    if (state.phase == AniPhase.LOGGED_OUT) return Row(modifier.background(PANEL).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Caps("AniList", Modifier, Arcade.accent, 11.sp, mono = true)
        Text(tr("Log in with AniList to see your list here"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 16.dp))
    }
    Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.phase == AniPhase.FAILED -> Column(Modifier.width(STEPPERS), verticalArrangement = Arrangement.Center) {
                Button(onClick = { if (!state.busy) { focus.retried = true; state.retry() } },
                    modifier = Modifier.onFocusChanged { if (it.isFocused) focus.retried = true }.focusRequester(focus.status).focusProperties { up = focus.main; down = focus.row }) {
                    Caps(if (state.busy) tr("Trying…") else tr("Try again"))
                }
            }
            state.phase == AniPhase.LOADING && data != null -> Column(Modifier.width(STEPPERS), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RowFace(tr("Status"), statusLabel(data.status), false, Modifier, minHeight = STEP_HEIGHT)
                RowFace(tr("Your score"), scoreLabel(data.score, state.format), false, Modifier, minHeight = STEP_HEIGHT)
            }
            state.phase == AniPhase.READY && data != null -> Column(Modifier.width(STEPPERS), verticalArrangement = Arrangement.spacedBy(4.dp)) { CardRows(data, state.format, edits, focus) }
        }
        Column(Modifier.width(BLOCK).fillMaxHeight().background(PANEL).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Caps("AniList", Modifier.weight(1f, fill = false), Arcade.accent, 11.sp, mono = true)
                data?.average?.takeIf { it > 0 }?.let { Text("$it", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 24.dp)) }
            }
            when {
                state.phase == AniPhase.FAILED -> CardNote(tr("Couldn't read your AniList list"))
                data == null -> CardNote(tr("Loading…"))
                else -> Progress(data)
            }
            if (state.phase == AniPhase.READY && data != null) stripNote(data, edits, finished, next, sync)?.let { (text, loud) ->
                Text(text, color = if (loud) Arcade.accent else Colors.dim, fontFamily = if (loud) LookFonts.ui else LookFonts.mono, fontSize = if (loud) 14.sp else 12.sp,
                    fontWeight = if (loud) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun stripNote(data: CardData, edits: TitleEdits, finished: Boolean, next: Int?, sync: AniListSync.SyncState): Pair<String, Boolean>? {
    val shown = edits.status.shown
    val score = if (edits.scoreOn) edits.score.shown ?: 0.0 else data.score
    return when {
        finished && shown != null && score <= 0.0 -> tr("You finished it. Rate it?") to true
        sync == AniListSync.SyncState.SAVED -> tr("Saved to AniList") to false
        sync == AniListSync.SyncState.WAITING -> tr("Will send when online") to false
        shown == "PLANNING" || shown == null -> next?.let { tr("Play Ep %d moves it to Watching on AniList.", it) to false }
        shown == "CURRENT" && data.episodes != null -> tr("Finishing Ep %d marks it Completed on AniList.", data.episodes) to false
        else -> null
    }
}

@Composable
private fun CardNote(text: String) =
    Text(text, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp))

private val PANEL = Color.Black.copy(alpha = 0.82f)
private val STEPPERS = 280.dp
private val BLOCK = 420.dp
private val STEP_HEIGHT = 40.dp

@Composable
private fun CardRows(data: CardData, format: String, edits: TitleEdits, focus: TitleFocus) {
    val status = edits.status
    val score = edits.score
    CommitSoon(status)
    CommitSoon(score)
    val listed = status.shown != null
    val current = if (edits.scoreOn) score.shown ?: 0.0 else data.score
    StepRow(tr("Status"), statusLabel(status.shown), Modifier.focusRequester(focus.status)
        .focusProperties { up = focus.main; down = if (listed && edits.scoreOn) focus.score else focus.row }, status::step, status::commit, minHeight = STEP_HEIGHT)
    StepRow(tr("Your score"), scoreLabel(current, format), Modifier.focusRequester(focus.score)
        .focusProperties { canFocus = listed && edits.scoreOn; up = focus.status; down = focus.row }, score::step, score::commit, minHeight = STEP_HEIGHT)
}

@Composable
private fun Progress(data: CardData) {
    val total = data.episodes
    if (total == null) Text(tr("%d episodes", data.progress), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    else {
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("${data.progress}", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("  / " + tr("%d episodes", total), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 4.dp))
        }
        ProgressBar(data.progress.toFloat() / total, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

@Composable
internal fun <T : Any> CommitSoon(stepper: Stepper<T>) {
    LaunchedEffect(stepper, stepper.shown) { delay(COMMIT_AFTER_MS); stepper.commit() }
}

private fun stepKey(e: KeyEvent, onStep: (Int) -> Unit): Boolean {
    val by = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return false }
    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onStep(by)
    return true
}

@Composable
internal fun StepRow(label: String, value: String, modifier: Modifier, onStep: (Int) -> Unit, onLeave: () -> Unit, valueMax: Dp = 136.dp, wrap: Boolean = false, minHeight: Dp = 44.dp, hint: HintKind = HintKind.VALUE) {
    var focused by remember { mutableStateOf(false) }
    RowFace(label, value, focused, valueMax = valueMax, wrap = wrap, minHeight = minHeight, modifier = modifier.hint(hint)
        .onFocusChanged { if (focused && !it.isFocused) onLeave(); focused = it.isFocused }
        .onKeyEvent { stepKey(it, onStep) }
        .semantics(mergeDescendants = true) {}
        .focusable())
}

@Composable
private fun RowFace(label: String, value: String, focused: Boolean, modifier: Modifier, valueMax: Dp = 136.dp, wrap: Boolean = false, minHeight: Dp = 44.dp) {
    Row(modifier.fillMaxWidth().heightIn(min = minHeight)
        .background(if (focused) Arcade.accent else block(6))
        .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (focused) Color.Black else Colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui,
            maxLines = if (wrap) 2 else 1, softWrap = wrap, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("‹  $value  ›", color = if (focused) Color.Black else Colors.text, fontSize = 14.sp, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = valueMax))
    }
}

@Composable
internal fun CommitOnExit(edits: TitleEdits, ready: Boolean) {
    val readyNow by rememberUpdatedState(ready)
    DisposableEffect(edits) { onDispose { if (readyNow) edits.commit() } }
}
