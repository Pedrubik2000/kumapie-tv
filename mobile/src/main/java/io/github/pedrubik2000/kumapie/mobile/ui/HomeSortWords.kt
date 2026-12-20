package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.found

@Composable
private fun rememberSort(prefs: SharedPreferences, watching: Boolean): HomeSort.Sort {
    val read = { p: SharedPreferences -> if (watching) HomeSort.watching(p) else HomeSort.planning(p) }
    val key = if (watching) HomeSort.WATCHING_KEY else HomeSort.PLANNING_KEY
    var sort by remember(prefs, watching) { mutableStateOf(read(prefs)) }
    DisposableEffect(prefs, watching) {
        val follow = SharedPreferences.OnSharedPreferenceChangeListener { p, k -> if (k == key) sort = read(p) }
        prefs.registerOnSharedPreferenceChangeListener(follow)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(follow) }
    }
    return sort
}

@Composable
internal fun SortedAniListRow(prefs: SharedPreferences, watching: Boolean, source: List<Mine>, inset: Dp, width: Dp, onOpen: (Found) -> Unit) {
    val sort = rememberSort(prefs, watching)
    val list = remember(source, sort) { HomeSort.sort(source, sort) }
    val state = rememberLazyListState()
    LaunchedEffect(sort) { state.scrollToItem(0) }
    CapsLabel(tr(if (watching) "Watching on AniList" else "Planning on AniList"), Modifier.padding(start = inset, end = 16.dp, top = 28.dp, bottom = 8.dp), Colors.text)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = inset, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        (if (watching) HomeSort.WATCHING else HomeSort.PLANNING).forEach { s ->
            CapsLabel(s.label(), Modifier.clickable { HomeSort.choose(prefs, watching, s) }.padding(vertical = 8.dp), if (s == sort) Colors.text else Colors.dim)
        }
    }
    LazyRow(state = state, contentPadding = PaddingValues(start = inset, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(list, key = { it.anilistId }) { m ->
            val today = if (m.watching) m.episodes?.let { tr("Ep %1\$d / %2\$d", m.progress, it) } ?: tr("Ep %d", m.progress) else ""
            Poster(m.cover, m.shown(), HomeSort.line(m, sort) ?: today, width, named = false) { onOpen(m.found()) }
        }
    }
}
