package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.data.RdAuth
import io.github.pedrubik2000.kumapie.data.RdAccount

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun RdCodeLogin(settings: Settings, token: String, onToken: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var device by remember { mutableStateOf<RdAuth.Device?>(null) }
    var said by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var done by remember(token) { mutableStateOf(RdAccount.state(settings) == RdAccount.State.OURS) }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val d = device
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            done -> Text(tr("✓ Logged in with Real-Debrid"), color = Colors.text, fontSize = 15.sp)
            d == null -> Pill(tr("Log in with Real-Debrid"), {
                said = ""
                job = scope.launch {
                    val auth = RdAuth()
                    runCatching { auth.start().also { device = it; open(it.url) }.let { auth.waitFor(it) } }
                        .onSuccess { RdAccount.store(settings, it); done = true; onToken(it.access) }
                        .onFailure { if (it is CancellationException) throw it; said = it.message ?: "$it" }
                    device = null
                }
            })
            else -> {
                Text(tr("Your code"), color = Glass.dim, fontSize = 12.sp)
                Text(d.user, color = Colors.accent, fontSize = 28.sp, fontFamily = LookFonts.mono)
                Text(tr("Enter it on the Real-Debrid page that just opened. kumapie continues by itself."), color = Glass.dim, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextCaps(tr("Open the page again"), { open(d.url) })
                    TextCaps(tr("Cancel"), { job?.cancel(); device = null })
                }
            }
        }
        if (said.isNotEmpty()) Text(said, color = Colors.unknown, fontSize = 13.sp)
    }
}
