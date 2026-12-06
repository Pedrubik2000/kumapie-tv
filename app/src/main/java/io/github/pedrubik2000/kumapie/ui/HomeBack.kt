package io.github.pedrubik2000.kumapie.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.i18n.tr

private const val EXIT_AGAIN_MS = 3_000L

internal fun againInTime(now: Long, last: Long) = now - last < EXIT_AGAIN_MS

@Composable
internal fun ExitOnSecondBack(enabled: Boolean) {
    val context = LocalContext.current
    var last by remember { mutableLongStateOf(-EXIT_AGAIN_MS) }
    BackHandler(enabled) {
        val now = SystemClock.uptimeMillis()
        if (againInTime(now, last)) (context as? android.app.Activity)?.moveTaskToBack(true)
        else { last = now; Toast.makeText(context, tr("Back again to exit"), Toast.LENGTH_SHORT).show() }
    }
}
