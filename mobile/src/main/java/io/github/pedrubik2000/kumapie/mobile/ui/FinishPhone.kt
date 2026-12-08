package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListNext
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Related
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.rememberRelated
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.Stepper
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.scoreLabel
import io.github.pedrubik2000.kumapie.ui.scoreStart
import io.github.pedrubik2000.kumapie.ui.scoreSteps
import kotlinx.coroutines.delay

private const val COMMIT_AFTER_MS = 1_500L

@Composable
internal fun FinishPhone(settings: Settings, media: Int?, titleId: String, show: String, type: String, onOpen: (Found) -> Unit, onSeries: (Found) -> Unit, onBack: () -> Unit) {
    val head by produceState<AniListNext.Head?>(null, media) { value = media?.let { AniListNext.head(it, settings.prefs) } }
    val related = rememberRelated(settings, titleId.takeIf { media != null })
    val writer = remember { AniListSync(settings.prefs) }
    val score = remember { Stepper(listOf(0.0), 0.0) { writer.score(titleId, it) } }
    var seen by remember { mutableStateOf<AniListSync.Seen?>(null) }
    LaunchedEffect(media) {
        if (media == null) return@LaunchedEffect
        seen = runCatching { settings.withAniList { writer.read(it, titleId) } }.getOrNull()?.also { s ->
            scoreSteps(s.format ?: settings.anilistFormat).let { score.rebase(scoreStart(it, s.entry.score), it) }
        }
    }
    LaunchedEffect(score.shown) { delay(COMMIT_AFTER_MS); score.commit() }
    DisposableEffect(score) { onDispose { score.commit() } }
    val toSeries = { if (titleId.isEmpty()) onBack() else onSeries(Found(titleId, type, head?.native?.ifEmpty { null } ?: show, head?.cover.orEmpty(), head?.year.orEmpty(), head?.banner.orEmpty())) }
    BackHandler(onBack = toSeries)
    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Hero(head, show, seen, score, settings.anilistFormat, toSeries)
        RelatedPhone(related, onOpen)
        Box(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Hero(head: AniListNext.Head?, show: String, seen: AniListSync.Seen?, score: Stepper<Double>, savedFormat: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        head?.banner?.takeIf { it.isNotEmpty() }?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color.Black, 0.55f to Color.Black.copy(alpha = 0.8f), 1f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black)))
        Column(Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            Text("✕ " + tr("Title page").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 13.sp, letterSpacing = 1.sp,
                modifier = Modifier.background(block(14)).clickable(onClick = onBack).padding(horizontal = 14.dp, vertical = 10.dp))
            CapsLabel(tr("Finished"), Modifier.padding(top = 28.dp))
            Text(head?.native?.ifEmpty { null } ?: show, color = Colors.text, fontFamily = LookFonts.jpBig, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp,
                modifier = Modifier.padding(top = 6.dp))
            head?.romaji?.takeIf { it.isNotEmpty() && it != head.native }?.let { Text(it, color = Colors.text, fontSize = 15.sp) }
            head?.let { Text(meta(it, seen), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            if (seen != null) ScoreRow(score, seen.format ?: savedFormat, seen.entry.status == "COMPLETED")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScoreRow(score: Stepper<Double>, format: String, completed: Boolean) {
    val steps = remember(format) { scoreSteps(format) }
    val shown = score.shown ?: 0.0
    val at = steps.indexOf(shown).coerceAtLeast(0)
    Column(Modifier.padding(top = 18.dp).widthIn(max = 460.dp)) {
        CapsLabel(tr("Your score"), Modifier.padding(bottom = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("−", color = Colors.text, fontSize = 24.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.size(44.dp).background(block(14)).clickable { score.step(-1) }.padding(top = 6.dp))
            Text(scoreLabel(shown, format), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 30.sp)
            if (shown > 0) Text("/ ${AniList.maxScore(format)}", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
            val colors = SliderDefaults.colors(thumbColor = Colors.text, activeTrackColor = Colors.accent, inactiveTrackColor = block(12))
            Slider(at.toFloat(), { score.step(it.toInt() - at) }, Modifier.weight(1f).height(36.dp), colors = colors, valueRange = 0f..steps.lastIndex.toFloat(),
                steps = (steps.size - 2).coerceAtLeast(0), thumb = { Box(Modifier.size(width = 8.dp, height = 20.dp).background(Colors.text)) },
                track = { SliderDefaults.Track(it, Modifier.height(4.dp), colors = colors, drawStopIndicator = null, drawTick = { _, _ -> }, thumbTrackGapSize = 0.dp) })
            Text("+", color = Colors.text, fontSize = 24.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.size(44.dp).background(block(14)).clickable { score.step(1) }.padding(top = 6.dp))
        }
        if (completed) Text("✓ " + tr("Completed on AniList"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun meta(head: AniListNext.Head, seen: AniListSync.Seen?): String = listOfNotNull(
    head.format.takeIf { it.isNotEmpty() }?.replace('_', ' '),
    head.episodes?.let { total -> tr("%1\$d of %2\$d episodes", seen?.entry?.progress?.takeIf { it > 0 } ?: total, total) },
    head.year.takeIf { it.isNotEmpty() },
).joinToString(" · ")

@Composable
internal fun RelatedPhone(related: Related, onOpen: (Found) -> Unit) {
    PosterRowPhone(tr("Watch next"), tr("in release order"), related.next, true, onOpen)
    PosterRowPhone(tr("You may also like"), tr("from AniList"), related.like, false, onOpen)
}

@Composable
private fun PosterRowPhone(title: String, note: String, posters: List<AniListNext.Poster>, tagNext: Boolean, onOpen: (Found) -> Unit) {
    if (posters.isEmpty()) return
    val width = if (wide()) 140.dp else 112.dp
    Row(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        Text(title.uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 14.sp, letterSpacing = 2.sp)
        Text(note, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp)
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(posters, key = { _, p -> p.found.id }) { i, p ->
            Column(Modifier.width(width).clickable { onOpen(p.found) }) {
                Box {
                    AsyncImage(p.found.poster, p.found.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(block(6)))
                    when {
                        p.watched -> Tag("✓ " + tr("Watched"), false)
                        tagNext && i == 0 -> Tag(tr("Next"), true)
                    }
                }
                Text(p.found.name, color = Colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                if (p.romaji != p.found.name) Text(p.romaji, color = Colors.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.meta, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Tag(text: String, accent: Boolean) =
    Text(text.uppercase(), color = if (accent) Color.Black else Colors.text, fontFamily = LookFonts.caps, fontSize = 10.sp, letterSpacing = 1.sp,
        modifier = Modifier.background(if (accent) Colors.accent else Color.Black).padding(horizontal = 6.dp, vertical = 3.dp))
