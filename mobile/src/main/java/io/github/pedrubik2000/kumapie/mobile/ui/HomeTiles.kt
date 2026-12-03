package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.data.resumeLine
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.NeutralPoster

/** A wide still (another episode in progress; a title page's episode): [mark] ✓ / ▶ and [progress] on it, [name] and [line] under it. */
@Composable
internal fun WideTile(image: Any?, name: String, line: String, progress: Float?, width: Dp = 296.dp, mark: String = "", onLongClick: (() -> Unit)? = null, onPlay: () -> Unit) {
    Column(Modifier.width(width).combinedClickable(onLongClick = onLongClick, onClick = onPlay)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Glass.solid)) {
            AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (mark.isNotEmpty()) Text(mark, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(8.dp).background(Glass.page.copy(alpha = 0.75f)).padding(horizontal = 8.dp, vertical = 2.dp))
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp))
        }
        Text(name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(line, color = Glass.dim, style = MaterialTheme.typography.bodySmall, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The Discover titles kept on Home (+ Home on a title's page), to stream later; nothing when there are none. */
@Composable
internal fun Streaming(library: Library, onOpen: (io.github.pedrubik2000.kumapie.data.Found) -> Unit) {
    var kept by remember { mutableStateOf(emptyList<io.github.pedrubik2000.kumapie.data.Found>()) }
    LaunchedEffect(Unit) { runCatching { library.discovery.let { io.github.pedrubik2000.kumapie.data.streamingRow(it.saved(), it.playedAt()) } }.onSuccess { kept = it } }
    if (kept.isEmpty()) return
    Column {
        Section(tr("Streaming"))
        LazyRow(contentPadding = PaddingValues(horizontal = GUTTER), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(kept.size, key = { kept[it].id }) { i -> kept[i].let { f -> Poster(f.poster, f.name, f.year, 110.dp) { onOpen(f) } } }
        }
    }
}

/** The episode left most recently: the show's poster cropped wide, where it was left and how easy it is. */
@Composable
internal fun ResumeCard(image: Any?, s: Show, e: Episode, onPlay: () -> Unit) {
    Surface(onClick = onPlay, shape = RoundedCornerShape(16.dp), color = Colors.surface, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).zIndex(1f)) { // the play button sits on its bottom edge, over the text
                NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
                AsyncImage(image, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
                // The art fades into the card, so the title under it reads as part of it.
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Colors.surface)))
                FilledIconButton(onClick = onPlay, modifier = Modifier.align(Alignment.BottomEnd).offset(y = 32.dp).padding(end = 16.dp).size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Colors.accent, contentColor = Color.Black)) {
                    Icon(Icons.Default.PlayArrow, tr("Resume"), Modifier.size(36.dp))
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Text(s.shown, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 72.dp))
                // Two lines, so a narrow card never cuts off how easy it is.
                Text(e.title, style = MaterialTheme.typography.bodyMedium, color = Colors.dim, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                Text(resumeLine(e), style = MaterialTheme.typography.bodyMedium, color = Colors.dim, maxLines = 1)
            }
        }
    }
}

/** Another show in progress: a small poster, the episode, time left; one tap plays it. */
@Composable
internal fun Tile(image: Any?, s: Show, e: Episode, modifier: Modifier, onPlay: () -> Unit) {
    Surface(onClick = onPlay, shape = RoundedCornerShape(12.dp), color = Colors.surface, modifier = modifier) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) {
                NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
                AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f)) {
                Text(s.shown, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.title, style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(resumeLine(e), style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
    }
}

// A tablet: a little smaller, so Continue and a whole type's grid fit on the first screen in landscape.
internal fun posterWidth(wide: Boolean) = if (wide) 112.dp else 118.dp

/** A poster with its title and [sub] below (and [progress] over it): shows and episodes look the same. */
@Composable
internal fun Poster(image: Any?, title: String, sub: String, width: Dp, progress: Float? = null, more: String? = null,
                    onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(Modifier.width(width).combinedClickable(onLongClick = onLongClick, onClick = onClick)) {
        Box {
            val art = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))
            NeutralPoster(title, art, fontSize = 15.sp) // shows where there's no poster (never an episode frame)
            AsyncImage(image, title, contentScale = ContentScale.Crop, modifier = art)
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        more?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1) }
    }
}
