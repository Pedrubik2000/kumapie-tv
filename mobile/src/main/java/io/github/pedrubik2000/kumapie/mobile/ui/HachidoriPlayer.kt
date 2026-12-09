package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.mobile.HachidoriMode
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.SubtitleTap

@Composable
internal fun hachidoriTaps(ctl: SceneController, pausedByTap: () -> Unit, onHidden: () -> Unit): ((SubtitleTap.Word) -> Boolean)? {
    val context = LocalContext.current
    if (!remember { HachidoriMode.on(context) }) return null
    val hidden by rememberUpdatedState(onHidden)
    DisposableEffect(Unit) {
        val h = HachidoriMode.of(context)
        h.onPopupHidden = { hidden() }
        onDispose { h.onPopupHidden = null; h.hidePopup() }
    }
    return { tap ->
        val segments = ctl.scene.cues.getOrNull(tap.line)?.segments?.map { it.text }
        val word = tap.onScreen
        val activity = context as? android.app.Activity
        val was = ctl.playing
        if (segments == null || word == null || activity == null || !HachidoriMode.show(activity, segments, tap.seg, word)) false
        else { if (was) { ctl.pause(); pausedByTap() }; true }
    }
}
