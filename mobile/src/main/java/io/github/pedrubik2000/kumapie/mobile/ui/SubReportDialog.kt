package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Intent
import android.net.Uri
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.Colors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CrashCollector
import io.github.pedrubik2000.kumapie.lang.SubReports
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import io.github.pedrubik2000.kumapie.player.SceneController
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SubReportDialog(ctl: SceneController, prefs: SharedPreferences, shift: Double?, close: () -> Unit) {
    val context = LocalContext.current
    var phase by remember { mutableStateOf("ask") }
    val report = remember { SubReports.of(ctl, prefs, shift) }
    val env = remember { CrashCollector.env(context, "mobile", BuildConfig.VERSION_NAME) }
    val scope = rememberCoroutineScope()
    LookSheet({ if (phase != "sending") close() }, androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true, confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || phase != "sending" })) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Report the subtitle timing of this episode to your PC?"), color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(when (phase) {
                "ask" -> tr("Sends the title, episode, video source, subtitle file, how they were fitted, the lines on screen and your last plays, nothing else.")
                "sending" -> tr("Sending…")
                else -> if (phase.startsWith("http")) tr("Open a ready-filled GitHub issue to send the report.") else phase
            }, color = Colors.dim, fontSize = 14.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (phase == "ask") Pill(tr("Not now"), close)
                when (phase) {
                    "ask" -> Pill(tr("Send"), {
                        phase = "sending"
                        scope.launch {
                            phase = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                SubReports.send(report, env) { io.github.pedrubik2000.kumapie.lang.PcReports.send(context, report, env) }
                            }.let { it.said ?: it.issue }
                        }
                    }, primary = true)
                    "sending" -> Unit
                    else -> if (!phase.startsWith("http")) Pill(tr("Close"), close, primary = true) else Pill(tr("Open the GitHub issue"), {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(phase)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        close()
                    }, primary = true)
                }
            }
        }
    }
}
