package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.graphics.RectangleShape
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

@Composable
internal fun WideTile(image: Any?, name: String, line: String, progress: Float?, width: Dp = 296.dp, mark: String = "", onLongClick: (() -> Unit)? = null, blur: Boolean = false, inside: String? = null, logo: String? = null, badge: String? = null, onPlay: () -> Unit) {
    Column(Modifier.width(width).combinedClickable(onLongClick = onLongClick, onClick = onPlay)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Glass.solid)) {
            AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().then(if (blur) Modifier.blur(16.dp) else Modifier))
            if (mark.isNotEmpty()) Text(mark, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(8.dp).background(Glass.page.copy(alpha = 0.75f)).padding(horizontal = 8.dp, vertical = 2.dp))
            if (inside != null) {
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
                Box(Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth(0.6f)) {
                    io.github.pedrubik2000.kumapie.ui.LogoTitle(logo, glow = false) {
                        Text(inside, color = Color.White, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.jpBig, fontSize = 22.sp, lineHeight = 26.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp))
            badge?.let { DeviceBadge(it, Modifier.align(Alignment.BottomEnd)) }
        }
        if (inside == null) Text(name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(line, color = Glass.dim, style = MaterialTheme.typography.bodySmall, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = if (inside != null) Modifier.padding(top = 8.dp) else Modifier)
    }
}

@Composable
internal fun showLogo(library: io.github.pedrubik2000.kumapie.mobile.offline.Library, s: Show): String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val key = s.id.takeIf { s.kind == "stream" && it.startsWith("kitsu:") }
    var logo by remember(key) { mutableStateOf(if (key == null) "" else io.github.pedrubik2000.kumapie.data.Logos.tmdbSaved(context, key) ?: io.github.pedrubik2000.kumapie.data.Logos.saved(context, key)) }
    LaunchedEffect(key) {
        key ?: return@LaunchedEffect
        if (logo != null && io.github.pedrubik2000.kumapie.data.Logos.settled(context, key)) return@LaunchedEffect
        logo = runCatching { io.github.pedrubik2000.kumapie.data.Logos.lookup(context, key) { library.discovery.discoverMeta("series", key) } }.getOrNull().orEmpty()
    }
    return logo
}

internal fun episodeName(e: org.json.JSONObject): String {
    val n = e.optInt("number")
    val title = e.optString("title").trim().takeUnless { it.isEmpty() || it == n.toString() || Regex("""(?i)(episode|ep\.?|第)\s*0*$n\s*(話)?""").matches(it) }
    return if (title == null) tr("Episode %1\$d", n) else "$n · $title"
}

@Composable
internal fun EpisodeRow(image: Any?, name: String, line: String, mark: String, zebra: Boolean, blur: Boolean, onLongClick: () -> Unit, badge: String? = null, below: @Composable () -> Unit = {}, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (zebra) io.github.pedrubik2000.kumapie.ui.block(6) else Color.Transparent).combinedClickable(onLongClick = onLongClick, onClick = onPlay)
        .padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(160.dp).aspectRatio(16f / 9f).background(Glass.solid)) {
            AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().then(if (blur) Modifier.blur(16.dp) else Modifier))
            if (mark.isNotEmpty()) Text(mark, color = if (mark == "▶") Color.Black else Color.White, fontSize = 12.sp,
                modifier = Modifier.background(if (mark == "▶") Colors.accent else Glass.page.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 1.dp))
            badge?.let { DeviceBadge(it, Modifier.align(Alignment.BottomEnd)) }
        }
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, color = Glass.dim, style = MaterialTheme.typography.bodySmall, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            below()
        }
    }
}

@Composable
internal fun ResumeCard(image: Any?, s: Show, e: Episode, onLongClick: () -> Unit, onPlay: () -> Unit) {
    Surface(shape = RectangleShape, color = Colors.surface, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).combinedClickable(onLongClick = onLongClick, onClick = onPlay)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).zIndex(1f)) {
                NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
                AsyncImage(image, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Colors.surface)))
                FilledIconButton(onClick = onPlay, modifier = Modifier.align(Alignment.BottomEnd).offset(y = 32.dp).padding(end = 16.dp).size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Colors.accent, contentColor = Color.Black)) {
                    Icon(Icons.Default.PlayArrow, tr("Resume"), Modifier.size(36.dp))
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Text(s.shown, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 72.dp))
                Text(e.title, style = MaterialTheme.typography.bodyMedium, color = Colors.dim, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                Text(resumeLine(e), style = MaterialTheme.typography.bodyMedium, color = Colors.dim, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun Tile(image: Any?, s: Show, e: Episode, modifier: Modifier, onLongClick: () -> Unit, onPlay: () -> Unit) {
    Surface(shape = RectangleShape, color = Colors.surface, modifier = modifier.combinedClickable(onLongClick = onLongClick, onClick = onPlay)) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RectangleShape)) {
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

internal fun posterWidth(wide: Boolean) = if (wide) 112.dp else 118.dp

@Composable
internal fun Poster(image: Any?, title: String, sub: String, width: Dp, progress: Float? = null, more: String? = null,
                    onLongClick: (() -> Unit)? = null, named: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.width(width).combinedClickable(onLongClick = onLongClick, onClick = onClick)) {
        Box {
            val art = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RectangleShape)
            NeutralPoster(title, art, fontSize = 15.sp)
            AsyncImage(image, title, contentScale = ContentScale.Crop, modifier = art)
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp))
        }
        if (named) JaName(title, MaterialTheme.typography.titleSmall.copy(color = Colors.text), 2, Modifier.padding(top = 6.dp))
        if (named || sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontFamily = if (named) null else io.github.pedrubik2000.kumapie.ui.LookFonts.mono, modifier = if (named) Modifier else Modifier.padding(top = 6.dp))
        more?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Colors.dim, maxLines = 1) }
    }
}
