package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Intent
import android.net.Uri

import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.Colors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CrashCollector
import io.github.pedrubik2000.kumapie.lang.CrashReport
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CrashPrompt(show: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<CrashReport?>(null) }
    var checked by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("ask") }
    var refused by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show && !checked) {
            delay(2_000)
            checked = true
            report = withContext(Dispatchers.IO) { CrashCollector.pending(context) }
        }
    }
    val r = report
    if (!show || r == null) return
    val env = remember { CrashCollector.env(context, "mobile", BuildConfig.VERSION_NAME) }
    val no = { CrashCollector.mark(context); report = null }
    LookDialog(tr("kumapie closed unexpectedly last time. Send the crash report?"), if (phase == "ask") no else ({ report = null }), busy = phase == "sending",
        body = {
            Text(when (phase) {
                "ask" -> tr("Sends the error, the device model and the app version — nothing else.")
                "sending" -> tr("Sending…")
                "sent" -> tr("Sent to your kumapie PC.")
                else -> (if (refused) tr("Your kumapie PC refused the report.") + " " else "") + tr("Open a ready-filled GitHub issue to send the report.")
            }, color = Colors.dim, fontSize = 14.sp)
        },
        buttons = {
            if (phase == "ask") Pill(tr("Not now"), no)
            when (phase) {
                "ask" -> Pill(tr("Send"), {
                    CrashCollector.mark(context)
                    phase = "sending"
                    scope.launch { val d = CrashCollector.send(context, r, env); refused = d.refused; phase = d.issue ?: "sent" }
                }, primary = true)
                "sending" -> Unit
                "sent" -> Pill(tr("OK"), { report = null }, primary = true)
                else -> Pill(tr("Open the GitHub issue"), {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(phase)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    report = null
                }, primary = true)
            }
        })
}
