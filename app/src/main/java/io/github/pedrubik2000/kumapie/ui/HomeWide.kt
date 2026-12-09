package io.github.pedrubik2000.kumapie.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import kotlinx.coroutines.delay
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery

internal const val GROW_MS = 180
internal val POSTER_W = 120.dp
internal val WIDE_W = 320.dp
private val CARD_H = 180.dp
private val INFO_H = 112.dp
private val LOGO_H = 42.dp
private val LOGO_BOX_W = 140.dp

@Composable
internal fun HomeCard(poster: String, banner: @Composable (Boolean) -> String, title: String, progress: Float?, hint: HintKind, modifier: Modifier,
                      info: @Composable () -> Unit, logo: @Composable () -> String? = { "" }, alwaysWide: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val width = animateDpAsState(if (focused || alwaysWide) WIDE_W else POSTER_W, tween(GROW_MS, easing = FastOutSlowInEasing), label = "grow")
    val wide by remember { derivedStateOf { alwaysWide || focused || width.value > POSTER_W } }
    Column(Modifier.layout { m, _ ->
        val w = width.value.roundToPx()
        val p = m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w))
        layout(w, p.height) { p.place(0, 0) }
    }) {
        Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(PosterSlab), border = arcadeCardBorder(PosterSlab), colors = arcadeCardColors(),
            modifier = modifier.hint(hint).onFocusChanged { focused = it.isFocused }.fillMaxWidth().height(CARD_H)) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(if (wide) WIDE_W else POSTER_W, CARD_H)) {
                    if (wide) Cover(banner(focused), title, Modifier.fillMaxSize(), showTitle = false, alignment = Alignment.TopCenter, description = title)
                    else Cover(poster, title.replace('.', ' ').replace('_', ' '), Modifier.fillMaxSize(), fontSize = 13.sp, description = title)
                }
                if (wide) Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp).width(LOGO_BOX_W)) { LogoTitle(logo()) { CardName(title) } }
                progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
            }
        }
        Box(Modifier.fillMaxWidth().height(INFO_H).padding(top = 12.dp).clipToBounds()) {
            if (focused) Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).width(WIDE_W)) { info() }
        }
    }
}

@Composable
internal fun cardBanner(key: String, fallback: String, type: String, api: Discovery, ask: Boolean): String {
    val context = LocalContext.current
    var big by remember(key, PicturePreview.version) { mutableStateOf(Backdrops.saved(context, key) ?: fallback) }
    if (ask) LaunchedEffect(key, PicturePreview.version) {
        if (Backdrops.saved(context, key) == null) { delay(PICTURE_DEBOUNCE_MS); Backdrops.get(context, api, type, key)?.let { big = it } }
    }
    return PicturePreview.of(key) ?: big
}

@Composable
internal fun TargetInfo(t: HeroTarget, levels: Levels?) {
    val d = levels?.of(t.kitsu())
    when (t) {
        is ContinueTarget -> InfoText(t.infoLine(System.currentTimeMillis() / 1000), d)
        is ListTarget -> InfoText(t.facts(), d)
        else -> Unit
    }
}

@Composable
private fun CardName(title: String) =
    Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(WIDE_W - 28.dp).height(LOGO_H), contentAlignment = Alignment.BottomStart) {
        Text(title, color = Colors.text, fontFamily = lookFace(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)))
    }
