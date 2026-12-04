package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.found
import io.github.pedrubik2000.kumapie.ui.pickFrom
import io.github.pedrubik2000.kumapie.ui.shown
import kotlinx.coroutines.delay

@Composable
internal fun PickPhone(pick: PickState, field: List<Mine>, levelOf: (String) -> TitleDifficulty?, describe: suspend (Mine) -> String, whyOf: suspend (Mine) -> List<String>, onOpen: (Found) -> Unit, onBrowse: () -> Unit) {
    val picks = pickFrom(field, pick.chosen)
    val m = picks.current
    val undo = pick.liveUndo()
    LaunchedEffect(m?.anilistId) { m?.let { pick.chosen = it.anilistId } }
    LaunchedEffect(pick.undo) {
        val u = pick.undo ?: return@LaunchedEffect
        delay((u.until - pick.clock()).coerceAtLeast(0))
        if (pick.undo === u) pick.undo = null
    }
    val scroll = rememberScrollState()
    val up = upright()
    LaunchedEffect(m?.anilistId) { if (up) scroll.animateScrollTo(0) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = if (wide()) 24.dp else 18.dp, vertical = 12.dp)) {
            if (m == null) NothingToPick(tr("Nothing left to pick right now."), tr("Add titles to your Planning list on AniList, or open Browse."), onBrowse)
            else if (upright()) PickUpright(pick, m, picks.next, levelOf, describe, whyOf, onOpen)
            else {
                CapsLabel(tr("Pick for me") + " · " + tr("From your Planning list"), Modifier.padding(bottom = 6.dp), Colors.dim)
                TitleBlock(m, levelOf(m.kitsuId), describe, wide()) {
                    Pill(tr("Watch"), { onOpen(m.found()) }, primary = true, icon = Icons.Default.PlayArrow, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LookButton({ pick.notForMe(m.anilistId, m.shown()) }, Modifier.weight(1f)) { CapsText("✕ " + tr("Not for me")) }
                        LookButton({ pick.skip(m.anilistId) }, Modifier.weight(1f)) { CapsText("↻ " + tr("Another")) }
                    }
                }
            }
            NotForMeList(pick, Modifier.padding(top = 12.dp))
        }
        if (undo != null) UndoBar(if (undo.skip) tr("Skipped") else tr("Not for me"), { pick.undoLast() }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun UndoBar(text: String, onUndo: () -> Unit, modifier: Modifier) =
    Row(modifier.fillMaxWidth().padding(12.dp).background(Colors.surface).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        LookButton(onUndo) { CapsText("↶ " + tr("Undo")) }
    }
