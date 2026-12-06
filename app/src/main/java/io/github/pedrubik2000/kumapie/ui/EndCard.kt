package io.github.pedrubik2000.kumapie.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.hasEpisode
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.Action

class EpisodeJump(val number: Int?, val canNext: Boolean, val canPrev: Boolean, val go: (Int, (String) -> Unit, () -> Unit) -> Unit)

fun episodeJump(id: String, type: String, go: (Int, (String) -> Unit, () -> Unit) -> Unit) = EpisodeJump(id.substringAfterLast(':').toIntOrNull(),
    hasEpisode(type, id, 1), hasEpisode(type, id, -1), go)

internal enum class CardKey { GO, BACK_TO_LINE, CLOSE }

internal fun opensCard(action: Action, index: Int, lastIndex: Int, skipping: Boolean, jump: EpisodeJump?): Int? = when {
    jump == null || lastIndex < 0 -> null
    action == Action.NEXT_SCENE && !skipping && index >= lastIndex -> 1
    action == Action.PREVIOUS_SCENE && index <= 0 && jump.canPrev -> -1
    else -> null
}

internal fun cardKey(code: Int, repeat: Int, step: Int, canGo: Boolean): CardKey? {
    val forward = if (step > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
    val away = if (step > 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
    return when {
        repeat > 0 -> null
        code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_B -> CardKey.CLOSE
        code == away -> CardKey.BACK_TO_LINE
        canGo && (code == forward || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) -> CardKey.GO
        else -> null
    }
}

internal fun cardEyebrow(step: Int, n: Int?): String = when {
    n == null -> tr(if (step > 0) "Past the last line" else "Before the first line")
    step > 0 -> tr("End of episode %d · past the last line", n)
    else -> tr("Start of episode %d · before the first line", n)
}

internal fun cardTitle(step: Int, target: Int?, canGo: Boolean): String = when {
    !canGo -> tr(if (step > 0) "No next episode" else "No previous episode")
    target == null -> tr(if (step > 0) "Next episode" else "Previous episode")
    step > 0 -> tr("Next: episode %d", target)
    else -> tr("Previous: episode %d", target)
}

@Composable
internal fun EndCard(step: Int, jump: EpisodeJump, canGo: Boolean, line: Int, facts: String) {
    val n = jump.number
    val target = n?.plus(step)?.takeIf { it >= 1 }
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), verticalArrangement = Arrangement.Bottom) {
        Column(Modifier.fillMaxWidth().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Colors.accent))
            Column(Modifier.padding(start = 48.dp, end = 48.dp, top = 32.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Caps(cardEyebrow(step, n), color = Colors.accent, fontSize = 13.sp, mono = true)
                Text(cardTitle(step, target, canGo), color = Colors.text, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
                Text(facts, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp)
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canGo) Caps((if (step > 0) "▶ " else "◀ ") + (target?.let { tr("Episode %d", it) } ?: cardTitle(step, null, true)) + if (step > 0) " →" else "",
                        color = Color.Black, fontSize = 16.sp, modifier = Modifier.background(Colors.accent).padding(horizontal = 24.dp, vertical = 16.dp))
                    Caps(if (!canGo) tr("Back") else (if (step > 0) "← " else "") + tr("Back to line %d", line) + if (step > 0) "" else " →",
                        color = Colors.text, fontSize = 16.sp, modifier = Modifier.background(block(14)).padding(horizontal = 24.dp, vertical = 16.dp))
                }
            }
        }
    }
}
