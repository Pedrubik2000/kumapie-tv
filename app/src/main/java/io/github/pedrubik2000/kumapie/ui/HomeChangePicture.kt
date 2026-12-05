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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr

internal class PictureAsk(val show: Show, val episode: Episode, val index: Int)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ChangePictureBand(ask: PictureAsk, api: Discovery, onDone: () -> Unit) {
    val context = LocalContext.current
    val pick = rememberPicturePick(ask.show, ask.episode, api)
    val me = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { me.requestFocus() } }
    Box(Modifier.fillMaxSize().swallowHeldOk().onPreviewKeyEvent { e ->
        val code = e.nativeKeyEvent.keyCode
        val down = e.type == KeyEventType.KeyDown
        when {
            code == KeyEvent.KEYCODE_BACK -> { if (!down) onDone(); true }
            code == KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) pick.step(-1); true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) pick.step(1); true }
            undoKey(e) -> { if (!down) { pick.save(context); onDone() }; true }
            else -> true
        }
    }.focusRequester(me).focusable()) { PictureBand(pick) }
}

@Composable
private fun PictureBand(pick: PicturePick) {
    val show = pick.show
    val list = pick.all
    val at = pick.at
    val current = pick.current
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
                pick.inUseLabel?.let { Text(tr("In use: %s", it), color = Colors.dim, fontSize = 11.sp, maxLines = 1) }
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
