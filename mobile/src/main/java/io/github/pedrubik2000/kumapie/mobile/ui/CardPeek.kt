package io.github.pedrubik2000.kumapie.mobile.ui

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.pedrubik2000.kumapie.data.SrsCard
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.noteCard
import io.github.pedrubik2000.kumapie.mobile.HachidoriMode
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun CardPeek() {
    val note by HachidoriMode.browsed.collectAsState()
    val id = note ?: return
    val context = LocalContext.current
    var gaveUp by remember(id) { mutableStateOf(false) }
    val card by produceState<SrsCard?>(null, id) {
        repeat(LOOKS) { value = noteCard(context, id); if (value != null) return@produceState; kotlinx.coroutines.delay(1000) }
        gaveUp = true
    }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(id) { onDispose { player[0]?.release(); player[0] = null } }
    val close = { HachidoriMode.browsed.value = null }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Colors.background).padding(24.dp)) {
            card?.let { c ->
                ReviewCard(c, shown = true, onShow = {}, onListen = {
                    player[0]?.release()
                    player[0] = MediaPlayer.create(context, Uri.parse(c.audio))?.apply { setOnErrorListener { _, _, _ -> true }; start() }
                }, onRate = null)
            } ?: Text(if (gaveUp) tr("This card has no line audio or picture, so it won't come up in Review.") else tr("Adding the line's audio and picture…"), color = Colors.dim, modifier = Modifier.align(Alignment.Center))
            Pill(tr("Close"), close, Modifier.align(Alignment.TopEnd))
        }
    }
}

private const val LOOKS = 20
