package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty

@Stable
internal class RowDim {
    var focused by mutableStateOf<Any?>(null)
}

@Stable
internal class FocusLift(private val row: RowDim, private val grow: Float, private val origin: TransformOrigin) {
    val on: Boolean get() = row.focused === this

    fun track(): Modifier = Modifier.onFocusChanged { if (it.isFocused) row.focused = this else release() }

    fun release() { if (row.focused === this) row.focused = null }

    fun lift(): Modifier = Modifier.graphicsLayer { scaleX = if (on) grow else 1f; scaleY = scaleX; transformOrigin = origin }
        .drawWithContent { drawContent(); if (row.focused.let { f -> f != null && f !== this@FocusLift }) drawRect(DIMMED) }
}

private val DIMMED = Color.Black.copy(alpha = 0.5f)
private val POSTER_ORIGIN = TransformOrigin(0.5f, 0f)

@Composable
internal fun FocusLift.onState(): State<Boolean> = remember(this) { derivedStateOf { on } }

internal fun lookFace(text: String): FontFamily = if (text.any { it.code >= 0x3000 }) LookFonts.jpBig else LookFonts.ui

@Composable
internal fun HeadingCaps(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), color = Colors.text, fontSize = 20.sp, fontFamily = LookFonts.caps, letterSpacing = 0.14.em, maxLines = 1,
        overflow = TextOverflow.Ellipsis, modifier = modifier)

internal val PIN_END = 800.dp

@Composable
internal fun Shelf(title: String, inset: Dp = 16.dp, state: LazyListState = rememberLazyListState(), modifier: Modifier = Modifier, end: Dp = PIN_END, content: LazyListScope.() -> Unit) {
    Column {
        HeadingCaps(title, Modifier.padding(start = inset))
        LazyRow(modifier, state = state, horizontalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(start = inset, end = end, top = 12.dp, bottom = 12.dp), content = content)
    }
}

@Composable
internal fun Poster(image: String, title: String, line: String, progress: Float?, modifier: Modifier, level: TitleDifficulty? = null, width: Dp = 110.dp,
                    dim: RowDim? = null, titleLines: Int = 1, hint: HintKind = HintKind.COVER, tag: (@Composable BoxScope.() -> Unit)? = null, onClick: () -> Unit) {
    val lift = dim?.let { remember(it) { FocusLift(it, 1.06f, POSTER_ORIGIN) } }
    lift?.let { l -> DisposableEffect(l) { onDispose { l.release() } } }
    Column(Modifier.width(width).then(lift?.lift() ?: Modifier)) {
        Card(scale = noGrow(), onClick = onClick, shape = arcadeCardShape(PosterSlab), border = if (lift == null) arcadeCardBorder(PosterSlab) else CardDefaults.border(),
            colors = arcadeCardColors(), modifier = modifier.hint(hint).then(lift?.track() ?: Modifier).fillMaxWidth().aspectRatio(2f / 3f)) {
            Box(Modifier.fillMaxSize()) {
                Cover(image, title.replace('.', ' ').replace('_', ' '), Modifier.fillMaxSize(), fontSize = 13.sp, description = title)
                level?.let { DifficultyTag(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
                tag?.invoke(this)
            }
        }
        val on = lift?.onState()?.value == true
        val caption = if (titleLines > 1) MaterialTheme.typography.bodyMedium.merge(Arcade.label).copy(fontSize = 12.sp, lineHeight = 15.sp) else MaterialTheme.typography.bodyMedium.merge(Arcade.label)
        Text(title, color = if (on) Color.Black else Colors.text, style = caption, maxLines = titleLines, minLines = titleLines, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp).background(if (on) Arcade.accent else Color.Transparent).padding(horizontal = if (titleLines > 1) 4.dp else 6.dp, vertical = 2.dp))
        Text(line, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
        if (progress != null) ProgressBar(progress, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

@Composable
internal fun DifficultyTag(level: TitleDifficulty, modifier: Modifier) =
    Text("${level.percent}%", color = Color.White, fontSize = 14.sp, style = Arcade.label,
        modifier = modifier.background(difficultyColour(level)).padding(horizontal = 6.dp, vertical = 2.dp))

@Composable
internal fun GlyphWarm(titles: String, lines: String, modifier: Modifier) {
    val ink = Color.White.copy(alpha = 1f / 255)
    Column(modifier.clipToBounds()) {
        Text(titles, color = ink, style = MaterialTheme.typography.bodyMedium.merge(Arcade.label))
        Text(lines, color = ink, style = MaterialTheme.typography.bodySmall)
    }
}
