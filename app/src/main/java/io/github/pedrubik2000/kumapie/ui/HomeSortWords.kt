package io.github.pedrubik2000.kumapie.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings

@Composable
private fun rememberedSort(prefs: SharedPreferences, watching: Boolean): HomeSort.Sort {
    fun read() = if (watching) HomeSort.watching(prefs) else HomeSort.planning(prefs)
    var sort by remember(prefs, watching) { mutableStateOf(read()) }
    DisposableEffect(prefs, watching) {
        val key = if (watching) HomeSort.WATCHING_KEY else HomeSort.PLANNING_KEY
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key || changed == null) sort = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return sort
}

@Composable
internal fun SortedPosters(source: List<Mine>, watching: Boolean, focus: HomeFocus, row: Int, scrollTo: (Int) -> Unit,
                          posters: @Composable (List<Mine>, HomeSort.Sort, LazyListState) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { Settings(context).prefs }
    val sort = rememberedSort(prefs, watching)
    val mines = remember(source, sort) { HomeSort.sort(source, sort) }
    val state = remember(row, mines, sort) { LazyListState().also { focus.rows[row] = it } }
    val words = if (watching) HomeSort.WATCHING else HomeSort.PLANNING
    var active by remember { mutableStateOf(false) }
    var cursor by remember(sort, active) { mutableStateOf(words.indexOf(sort)) }
    val label = words[cursor].label().uppercase()
    Row(Modifier.padding(start = RAIL).onFocusChanged {
        active = it.isFocused
        if (active) {
            focus.row = row
            focus.folded = true
            focus.target = ListTarget(mines[state.firstVisibleItemIndex % mines.size])
            scrollTo(row)
        }
    }.onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (it.key) {
            Key.DirectionLeft -> cursor = (cursor - 1).coerceAtLeast(0)
            Key.DirectionRight -> cursor = (cursor + 1).coerceAtMost(words.lastIndex)
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                HomeSort.choose(prefs, watching, words[cursor])
                state.requestScrollToItem(0)
            }
            Key.DirectionDown -> return@onPreviewKeyEvent focus.refocus(row, mines[state.firstVisibleItemIndex % mines.size].anilistId)
            else -> return@onPreviewKeyEvent false
        }
        true
    }.semantics { contentDescription = label }.focusable().fitSortWords()) {
        words.forEachIndexed { i, word ->
            val lit = active && i == cursor
            Text(word.label().uppercase(), fontFamily = LookFonts.caps, fontSize = 14.sp, maxLines = 1, softWrap = false,
                color = if (lit) Color.Black else if (word == sort) Colors.text else Colors.dim,
                modifier = Modifier.background(if (lit) Arcade.accent else Color.Transparent).padding(horizontal = 7.dp, vertical = 4.dp))
        }
    }
    posters(mines, sort, state)
}

private fun Modifier.fitSortWords() = layout { measurable, constraints ->
    val words = measurable.measure(constraints.copy(maxWidth = Constraints.Infinity))
    val width = minOf(words.width, constraints.maxWidth)
    layout(width, words.height) {
        if (width == words.width) words.place(0, 0)
        else words.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = width.toFloat() / words.width
            scaleY = scaleX
        }
    }
}
