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

/** "Report subtitle timing": CrashPrompt's dialog (PC first, else a ready-filled GitHub issue) for the subtitle lines on screen. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SubReportDialog(ctl: SceneController, prefs: SharedPreferences, shift: Double?, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf("ask") }
    var refused by remember { mutableStateOf(false) }
    val report = remember { SubReports.of(ctl, prefs, shift) }
    val env = remember { CrashCollector.env(context, "mobile", BuildConfig.VERSION_NAME) }
    // Refuses to hide while sending: a hidden sheet would stay composed and the result (or the GitHub button) never show.
    LookSheet({ if (phase != "sending") close() }, androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true, confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || phase != "sending" })) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Report the subtitle timing of this episode to your PC?"), color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(when (phase) {
                "ask" -> tr("Sends the title, episode, subtitle file, the shifts and the lines on screen, nothing else.")
                "sending" -> tr("Sending…")
                "sent" -> tr("Sent to your kumapie PC.")
                else -> (if (refused) tr("Your kumapie PC refused the report.") + " " else "") + tr("Open a ready-filled GitHub issue to send the report.")
            }, color = Colors.dim, fontSize = 14.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (phase == "ask") Pill(tr("Not now"), close)
                when (phase) {
                    "ask" -> Pill(tr("Send"), {
                        phase = "sending"
                        scope.launch { val d = SubReports.send(context, report, env); refused = d.refused; phase = d.issue ?: "sent" }
                    }, primary = true)
                    "sending" -> Unit
                    "sent" -> Pill(tr("OK"), close, primary = true)
                    else -> Pill(tr("Open the GitHub issue"), {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(phase)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        close()
                    }, primary = true)
                }
            }
        }
    }
}
