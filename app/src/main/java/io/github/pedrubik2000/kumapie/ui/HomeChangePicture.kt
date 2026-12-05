package io.github.pedrubik2000.kumapie.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr

internal object PicturePreview {
    var shown by mutableStateOf<Pair<String, String>?>(null)
    var version by mutableIntStateOf(0)
    fun of(id: String?): String? = shown?.takeIf { it.first == id }?.second
}

internal class PictureAsk(val show: Show, val episode: Episode, val index: Int)

private const val AUTO = "auto"

internal fun pictureLabel(c: Backdrops.Choice): String = when (c.kind) {
    AUTO -> tr("Automatic")
    "kitsu" -> tr("Kitsu cover")
    "backdrop" -> tr("Backdrop")
    "anilist" -> tr("AniList banner")
    else -> tr("Episode %s", c.episode.toString())
}

internal fun withAutomatic(found: List<Backdrops.Choice>): List<Backdrops.Choice> =
    listOf(Backdrops.Choice(AUTO, (found.firstOrNull { it.kind == "backdrop" } ?: found.firstOrNull { it.kind == "kitsu" })?.url.orEmpty())) + found

internal fun inUse(all: List<Backdrops.Choice>, chosen: String?): Int =
    chosen?.let { c -> all.indexOfFirst { it.kind != AUTO && it.url == c } }?.takeIf { it > 0 } ?: 0

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ChangePictureBand(ask: PictureAsk, api: Discovery, onDone: () -> Unit) {
    val context = LocalContext.current
    val show = ask.show
    val chosen = remember(show.id) { Backdrops.chosen(context, show.id) }
    var all by remember { mutableStateOf<List<Backdrops.Choice>?>(null) }
    var at by remember { mutableIntStateOf(0) }
    val me = remember { FocusRequester() }
    LaunchedEffect(show.id) {
        runCatching { me.requestFocus() }
        val found = runCatching { Backdrops.choices(context, api, if (ask.episode.id == show.id) "movie" else "series", show.id) }.getOrDefault(emptyList())
        withAutomatic(found).let { all = it; at = inUse(it, chosen) }
    }
    val list = all
    val current = list?.getOrNull(at)
    LaunchedEffect(current) { PicturePreview.shown = current?.url?.takeIf { it.isNotEmpty() }?.let { show.id to it } }
    DisposableEffect(Unit) { onDispose { PicturePreview.shown = null } }
    val save = {
        if (current != null) {
            Backdrops.choose(context, show.id, current.url.takeIf { current.kind != AUTO })
            PicturePreview.version++
        }
        onDone()
    }
    Box(Modifier.fillMaxSize().swallowHeldOk().onPreviewKeyEvent { e ->
        val code = e.nativeKeyEvent.keyCode
        val n = list?.size ?: 0
        when {
            code == KeyEvent.KEYCODE_BACK -> { if (e.type == KeyEventType.KeyUp) onDone(); true }
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (e.type == KeyEventType.KeyDown && n > 0) at = (at - 1 + n) % n; true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (e.type == KeyEventType.KeyDown && n > 0) at = (at + 1) % n; true }
            undoKey(e) -> { if (e.type == KeyEventType.KeyUp) save(); true }
            else -> true
        }
    }.focusRequester(me).focusable()) { PictureBand(show, list, at, chosen) }
}

@Composable
private fun PictureBand(show: Show, list: List<Backdrops.Choice>?, at: Int, chosen: String?) {
    val current = list?.getOrNull(at)
    Row(Modifier.fillMaxWidth().background(Color.Black).drawBehind {
        drawLine(Arcade.accent, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }.padding(start = RAIL, end = 24.dp, top = 58.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(240.dp)) {
            HeroLabel(tr("Change picture"))
            val name = shortTitle(show.shown)
            Text(name, color = Colors.text, fontFamily = lookFace(name), fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.width(320.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().background(Arcade.accent).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("◀", color = Color.Black, fontSize = 16.sp)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text((current?.let(::pictureLabel) ?: tr("Loading pictures…")).uppercase(), color = Color.Black, fontFamily = LookFonts.caps,
                        fontSize = 20.sp, letterSpacing = 0.06.em, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (list != null) Text(tr("%1\$s of %2\$s", (at + 1).toString(), list.size.toString()), color = Color.Black, fontSize = 11.sp)
                }
                Text("▶", color = Color.Black, fontSize = 16.sp)
            }
            Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    list?.indices?.forEach { i -> Box(Modifier.size(if (i == at) 16.dp else 7.dp, 3.dp).background(if (i == at) Arcade.accent else block(14))) }
                }
                if (list != null) Text(tr("In use: %s", pictureLabel(list[inUse(list, chosen)])), color = Colors.dim, fontSize = 11.sp, maxLines = 1)
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            KeyCap("OK")
            Text(tr("Use this"), color = Colors.text, fontSize = 13.sp, maxLines = 1, softWrap = false)
            Box(Modifier.width(6.dp).height(1.dp))
            KeyCap("BACK")
            Text(tr("Cancel"), color = Colors.text, fontSize = 13.sp, maxLines = 1, softWrap = false)
        }
    }
}
