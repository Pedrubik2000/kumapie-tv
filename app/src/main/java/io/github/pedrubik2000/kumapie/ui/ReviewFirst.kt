package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Discovery
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay

private const val SECONDS_PER_CARD = 20
private const val COUNT_FROM = 3

internal class ReviewFirst(val due: Int, val start: (Show, Episode) -> Unit)

internal val LocalReviewFirst = compositionLocalOf<ReviewFirst?> { null }

internal class ReviewThen(val number: Int?, val start: () -> Unit)

internal fun minutesFirst(due: Int) = maxOf(1, (due * SECONDS_PER_CARD + 59) / 60)

internal fun dueText(due: Int) = (if (due == 1) tr("1 card due") else tr("%1\$d cards due", due)) + " · " + tr("~%1\$d min first", minutesFirst(due))

internal fun startIfResumed(lifecycle: Lifecycle, start: () -> Unit) { if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start() }

@Composable
internal fun rememberReviewDue(api: Discovery, lang: String?): Int? {
    val context = LocalContext.current
    val due by produceState<Int?>(null, api, lang, DueTick.n) { value = lang?.let { runCatching {
        if (api is Api) api.srsDue(it).due else io.github.pedrubik2000.kumapie.lang.ownDueCount(context, it, reviewedOnly = true) }.getOrNull() } ?: value ?: 0; startMark("due $value") }
    return due
}

internal suspend fun runCountdown(from: Int, onTick: (Int) -> Unit, pause: suspend () -> Unit = { delay(1_000) }) {
    for (n in from downTo 1) { onTick(n); pause() }
}

@Composable
internal fun StartsIn(then: ReviewThen, onHome: () -> Unit) {
    val ok = remember { FocusRequester() }
    var left by remember { mutableIntStateOf(COUNT_FROM) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { runCountdown(COUNT_FROM, { left = it }); startIfResumed(owner.lifecycle, then.start) } }
    LaunchedEffect(Unit) { ok.focusSoon() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("All done for now"), color = Colors.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = then.start, modifier = Modifier.focusRequester(ok)) {
                    Caps(then.number?.let { tr("Episode %1\$d starts in %2\$d", it, left) } ?: tr("Starts in %1\$d", left))
                }
                Button(onClick = onHome) { Caps(tr("Back to Home")) }
            }
        }
    }
}
