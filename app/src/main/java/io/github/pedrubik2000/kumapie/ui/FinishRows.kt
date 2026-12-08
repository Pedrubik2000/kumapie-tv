package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.AniListNext
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Related
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.rememberRelated
import io.github.pedrubik2000.kumapie.i18n.tr

@Composable
internal fun RelatedRows(related: Related, hint: HintKind, first: FocusRequester, modifier: Modifier = Modifier, onOpen: (Found) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosterRow(tr("Watch next"), tr("in release order"), related.next, hint, first, true, onOpen)
        PosterRow(tr("You may also like"), tr("from AniList"), related.like, hint, first.takeIf { related.next.isEmpty() }, false, onOpen)
    }
}

@Composable
internal fun CompletedRows(settings: Settings, title: Found, completed: Boolean, modifier: Modifier) {
    val first = remember { FocusRequester() }
    RelatedRows(rememberRelated(settings, AniListSync.titleOf(title.id).takeIf { completed }), HintKind.COVER, first, modifier) { OpenTitle.found = it }
}

@Composable
private fun PosterRow(title: String, note: String, posters: List<AniListNext.Poster>, hint: HintKind, first: FocusRequester?, tagNext: Boolean, onOpen: (Found) -> Unit) {
    if (posters.isEmpty()) return
    Column {
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Caps(title, color = Colors.text, fontSize = 12.sp)
            Text(note, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(end = 32.dp)) {
            itemsIndexed(posters, key = { _, p -> p.found.id }) { i, p ->
                val tag = when {
                    p.watched -> tr("Watched") to false
                    tagNext && i == 0 -> tr("Next") to true
                    else -> null
                }
                Poster(p.found.poster, listOf(p.found.name, p.romaji).distinct().joinToString("\n"), p.meta, null, if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier,
                    width = 100.dp, titleLines = 2, hint = hint, tag = tag?.let { (text, accent) -> { PosterTag(if (accent) text else "✓ $text", accent) } }) { onOpen(p.found) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PosterTag(text: String, accent: Boolean) =
    Caps(text, Modifier.align(Alignment.TopStart).background(if (accent) Arcade.accent else Color.Black).padding(horizontal = 4.dp, vertical = 2.dp),
        color = if (accent) Color.Black else Colors.text, fontSize = 8.sp)
