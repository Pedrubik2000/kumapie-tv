package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.lang.minedNote
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.Action
import io.github.pedrubik2000.kumapie.player.Binding
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker

@Composable
internal fun PlayerHints(ctl: SceneController, picker: WordPicker, rating: TvRating, card: TvCardState, watch: Map<Binding, Action>,
                         pick: Map<Binding, Action>, modifier: Modifier, nextEnds: Boolean = false, previousEnds: Boolean = false) {
    fun hint(keys: Map<Binding, Action>, action: Action, label: String, on: Boolean = false, extra: String = ""): Hint? =
        forInput(keys.filterValues { it == action }.keys).firstOrNull()?.let { b -> Hint(tr(label) + extra, on, hold = b.long) { KeyHint(b, Colors.text, holdWord = false) } }
    fun line() = hint(pick, Action.PICK_READING, "Line") ?: hint(pick, Action.PICK_REPLAY_LINE, "Line")
    val ends = if (nextEnds) hint(watch, Action.NEXT_SCENE, "End of episode", on = true) else null
    val picked = pickedCard(ctl, picker)
    val own = LocalContext.current.let { context -> remember(ctl.lang) { runCatching { ownCards(context, ctl.settings, ctl.lang) }.getOrDefault(false) } }
    val shown = picker.isOpen && picker.cardOpen
    val removable = picker.isOpen && !rating.fresh && picker.selected?.word?.let { k -> runCatching { TvMining.languages.of(ctl.lang).known.minedNote(k) != null }.getOrDefault(false) } == true
    val mine = if (rating.fresh) "Undo" else if (own) "Add to reviews" else "Add to Anki"
    val bigger = when {
        !shown -> null
        card.open -> hint(pick, Action.PICK_UP, "Fewer meanings")
        card.stops.isNotEmpty() -> hint(pick, Action.PICK_DOWN, "Walk the rows").takeIf { card.focus < card.stops.size - 1 }
        card.more -> hint(pick, Action.PICK_DOWN, "More meanings")
        else -> null
    }
    val ok = card.stops.getOrNull(card.focus)?.let { s ->
        when { s.group == MEANINGS -> "More meanings"; s.hw == null -> "Show all"; !card.isUsed(s.hw) -> "Use this word"; card.unfolded == altKey(s.hw) -> "Fold"; else -> "Unfold" }
    }
    val hints: List<Hint?> = when {
        rating.open -> listOf(backHint("Cancel"))
        picker.isOpen && picker.inDef -> listOf(moveHint("Word", "←→"), hint(pick, Action.PICK_DOWN, "Back to the line"),
            hint(pick, Action.PICK_AUDIO, "Hear"), hint(pick, Action.PICK_MARK_KNOWN, "Known"), backHint("Close"))
        shown && picked?.second in RATEABLE -> listOf(moveHint("Word", "←→"), bigger, hint(pick, Action.PICK_AUDIO, ok ?: "Rate card", on = true),
            hint(pick, Action.PICK_HEAR, "Hear"), line(), if (removable) hint(pick, Action.PICK_MINE, "Remove card") else null, hint(pick, Action.PICK_MARK_KNOWN, "Known"), backHint("Close"))
        shown -> listOf(moveHint("Word", "←→"), bigger, hint(pick, Action.PICK_AUDIO, ok ?: "Hear"),
            line(), hint(pick, Action.PICK_MINE, if (removable) "Remove card" else mine, extra = card.focusedName()?.let { " · $it" }.orEmpty()),
            hint(pick, Action.PICK_MARK_KNOWN, "Known"), backHint("Close"))
        picker.isOpen -> listOf(moveHint("Word", "←→"), hint(pick, Action.PICK_AUDIO, "Meaning"),
            line(), hint(pick, Action.PICK_MINE, if (removable) "Remove card" else mine),
            hint(pick, Action.PICK_MARK_KNOWN, "Known"), backHint("Close"))
        ctl.atSceneEnd -> listOf(hint(watch, Action.PLAY_PAUSE, "Play"), hint(watch, Action.REPLAY_LINE, "Line"),
            hint(watch, Action.WORD_PICKER, "Pick a word"), hint(watch, Action.PREVIOUS_SCENE, if (previousEnds) "Previous episode" else "Previous"),
            ends, hint(watch, Action.OPTIONS, "Options"))
        !ctl.playing -> listOf(hint(watch, Action.PLAY_PAUSE, "Play"), hint(watch, Action.WORD_PICKER, "Pick a word"),
            hint(watch, Action.REPLAY_LINE, "Line"), ends, hint(watch, Action.OPTIONS, "Options"))
        else -> emptyList()
    }
    hints.filterNotNull().takeIf { it.isNotEmpty() }?.let { BareHints(it, modifier) }
}

@Composable
internal fun RatedToast(rating: TvRating, pick: Map<Binding, Action>, modifier: Modifier) {
    Row(modifier.background(Color.Black).padding(horizontal = 24.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Caps(rating.said, color = Colors.due, fontSize = 13.sp, mono = true)
        Text(rating.last?.first.orEmpty(), color = Colors.text, fontSize = 15.sp)
        forInput(pick.filterValues { it == Action.PICK_MINE || it == Action.PICK_UNDO }.keys).firstOrNull()?.let { KeyHint(it) }
        Text(tr("Undo"), color = Colors.text, fontSize = 13.sp)
        if (rating.today > 0) Text(tr("Reviewed from episodes today: %d", rating.today), color = Colors.dim, fontSize = 13.sp)
    }
}

@Composable
internal fun BoxScope.SkipPill(ctl: SceneController) {
    val target by remember(ctl) { derivedStateOf { ctl.skipTarget() } }
    val ending by remember(ctl) { derivedStateOf { ctl.skipIsEnding() } }
    val to = target ?: return
    Column(Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 64.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.background(Colors.accent).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("→", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 5.dp))
            Caps(if (ending) tr("Skip ending") else tr("Skip intro"), color = Color.Black, fontSize = 13.sp)
        }
        val left = (to - ctl.position).toInt().coerceAtLeast(0)
        val time = "%d:%02d".format(left / 60, left % 60)
        Text(if (ending) tr("ending song · %s left", time) else tr("opening song · %s left", time), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp)
    }
}
