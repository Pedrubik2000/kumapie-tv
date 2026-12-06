package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester

internal object TitleEntry {
    var episodes = false

    fun take() = episodes.also { episodes = false }
}

internal suspend fun FocusRequester.focusOr(fallback: FocusRequester) {
    repeat(10) {
        withFrameNanos { }
        if (runCatching { requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return
    }
    fallback.focusSoon()
}
