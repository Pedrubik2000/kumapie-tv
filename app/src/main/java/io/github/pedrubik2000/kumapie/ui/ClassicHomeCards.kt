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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown

private val CARD_ORIGIN = TransformOrigin(0f, 0.4f)

@Composable
internal fun ResumeCard(s: Show, e: Episode, index: Int, dim: RowDim, modifier: Modifier, width: Dp, picture: String? = null, airs: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val lift = remember(dim) { FocusLift(dim, 1.05f, CARD_ORIGIN) }
    DisposableEffect(lift) { onDispose { lift.release() } }
    val on by lift.onState()
    Column(Modifier.width(width).then(lift.lift())) {
        Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(RowSlab), border = CardDefaults.border(), colors = arcadeCardColors(),
            modifier = modifier.hint(HintKind.CONTINUE).then(lift.track()).fillMaxWidth().aspectRatio(16f / 9f)) {
            Box(Modifier.fillMaxSize()) {
                Cover(picture ?: s.poster, s.title, Modifier.fillMaxSize(), showTitle = false, alignment = Alignment.TopCenter)
                Text("%02d".format(index + 1), color = if (on) Color.Black else Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopStart).clearAndSetSemantics {}.background(if (on) Arcade.accent else Color.Black).padding(horizontal = 8.dp, vertical = 3.dp))
                if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            }
        }
        val name = shortTitle(s.shown)
        Text(name, color = Colors.text, fontFamily = lookFace(name), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
        Text("${e.title} · ${airs ?: resumeLine(e)}", color = if (airs == null) Colors.dim else Colors.dim.copy(alpha = 0.6f), fontFamily = LookFonts.mono, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun titlePicture(s: Show, e: Episode, api: io.github.pedrubik2000.kumapie.data.Discovery?): String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    var big by androidx.compose.runtime.remember(s.id, PicturePreview.version) { androidx.compose.runtime.mutableStateOf(io.github.pedrubik2000.kumapie.data.Backdrops.saved(context, s.id)) }
    if (s.kind == "stream" && api != null) androidx.compose.runtime.LaunchedEffect(s.id, PicturePreview.version) {
        if (big == null) big = io.github.pedrubik2000.kumapie.data.Backdrops.get(context, api, if (e.id == s.id) "movie" else "series", s.id)
    }
    return PicturePreview.of(s.id) ?: big
}
