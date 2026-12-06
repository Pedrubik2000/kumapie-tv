package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.Mic
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr

@Composable
internal fun DiscoverColumn(mode: DiscoverMode, entry: FocusRequester, link: Link, toRail: () -> FocusRequester, onMode: (DiscoverMode) -> Unit, backToRail: Boolean,
                            modifier: Modifier, extras: @Composable ColumnScope.(Modifier) -> Unit) {
    val firstRow = remember { FocusRequester() }
    val sides = Modifier.fillMaxWidth().focusProperties { if (link.ready) right = link.to; left = toRail() }
    Column(modifier.width(PANEL_WIDTH).onBackKey(backToRail) { runCatching { toRail().requestFocus() } }.sideColumn().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DiscoverMode.entries.forEachIndexed { i, m ->
            val place = if (m == mode) Modifier.focusRequester(entry) else if (i == 0) Modifier.focusRequester(firstRow) else Modifier
            val toLine = if (i == 0) Modifier.focusProperties { up = MissingKeyLine.up(if (m == mode) entry else firstRow) } else Modifier
            ListRow(m.label(), null, m == mode, { onMode(m) }, sides.then(place).then(toLine), link.ready)
        }
        extras(sides)
    }
}

@Composable
internal fun ColumnScope.NextPicks(next: List<Mine>, levels: Levels?, sides: Modifier, onPick: (Mine) -> Unit) {
    if (next.isEmpty()) return
    Section(tr("Next picks").uppercase())
    next.forEachIndexed { i, m ->
        key(i) {
            FlatButton({ onPick(m) }, sides.hint(HintKind.NEXT)) {
                Cover(m.cover, "", Modifier.width(32.dp).height(48.dp), showTitle = false, description = null)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(m.shown(), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    levels?.of(m.kitsuId)?.let { DifficultyTag(it, Modifier) }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.BrowseFilterRows(state: BrowseState, loggedIn: Boolean, sides: Modifier) {
    val f = state.filters
    LaunchedEffect(state.text) { state.commitText() }
    TvTextField(state.text, { state.text = it }, onDone = state::commitText, sides.focusRequester(state.field).onFocusChanged { state.fieldFocus = it.isFocused }, placeholder = tr("Search all anime"),
        onClose = { state.commitText(); state.toResults = state.text.isNotBlank() })
    SpeakRow(state, sides)
    Section(tr("Filters").uppercase())
    FilterRow(tr("Sort"), f.sort.label(), sides, { by -> state.pick(f.copy(sort = f.sort.step(by))) })
    FilterRow(tr("Genres"), picksLabel(f.genres), sides.focusRequester(state.links.genres), {}, onOpen = { state.links.open(PickerKind.GENRES) })
    FilterRow(tr("Tags"), picksLabel(f.tags), sides.focusRequester(state.links.tags), {}, onOpen = { state.links.open(PickerKind.TAGS) })
    FilterRow(tr("Format"), f.format.label(), sides, { by -> state.pick(f.copy(format = f.format.step(by))) })
    FilterRow(tr("Year"), f.year.label(), sides, { by -> state.pick(f.copy(year = f.year.step(by))) })
    FilterRow(tr("Airing"), f.airing.label(), sides, { by -> state.pick(f.copy(airing = f.airing.step(by))) })
    FilterRow(tr("Episodes"), f.episodes.label(), sides, { by -> state.pick(f.copy(episodes = f.episodes.step(by))) })
    if (loggedIn) FilterRow(tr("My list"), f.mine.label(), sides, { by -> state.pick(f.copy(mine = f.mine.step(by, true))) })
    FilterRow(tr("Difficulty"), limitLabel(f.limit), sides, { by -> state.pick(f.copy(limit = (f.limit + by).coerceIn(0, LIMIT_MAX))) })
}

internal fun BrowseState.commitText() {
    val next = filters.typed(text)
    if (next != filters) pick(next)
}

private fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ja-JP")

@Composable
private fun SpeakRow(state: BrowseState, sides: Modifier) {
    val context = LocalContext.current
    val available = remember { context.packageManager.queryIntentActivities(speechIntent(), 0).isNotEmpty() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { state.text = it; state.commitText(); state.toResults = true }
    }
    if (available) FlatButton({ runCatching { launcher.launch(speechIntent()) } }, sides.hint(HintKind.CHOOSE).onFocusChanged { state.speakFocus = it.isFocused }) { f ->
        androidx.tv.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, null, tint = if (f) androidx.compose.ui.graphics.Color.Black else Colors.dim,
            modifier = Modifier.padding(end = 10.dp).then(Modifier.height(20.dp).width(20.dp)))
        Caps(tr("Speak"))
    }
}
