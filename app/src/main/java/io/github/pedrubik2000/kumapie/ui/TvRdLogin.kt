package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.RdAccount
import io.github.pedrubik2000.kumapie.data.RdAuth
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Composable
internal fun RdLoginRow(settings: Settings, modifier: Modifier = Modifier, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var device by remember { mutableStateOf<RdAuth.Device?>(null) }
    var said by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var logged by remember { mutableStateOf((RdAccount.state(settings) == RdAccount.State.OURS)) }
    if (logged) return SetRow("Real-Debrid", tr("Logged in: videos come from Real-Debrid"), modifier) { SetPill(tr("Logged in"), it) }
    ActionRow(tr("Log in with Real-Debrid"), tr("Shows a code to type at real-debrid.com/device, on your phone or computer"),
        if (device != null) tr("Waiting…") else tr("Log in"), modifier) {
        if (job?.isActive == true) return@ActionRow
        said = ""
        job = scope.launch {
            val auth = RdAuth()
            runCatching { auth.start().also { device = it }.let { auth.waitFor(it) } }
                .onSuccess { RdAccount.store(settings, it); logged = true; device = null; onSaved() }
                .onFailure { if (it is CancellationException) throw it; device = null; said = it.message.orEmpty() }
        }
    }
    device?.let {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(tr("Go to %1\$s and type", it.url.substringAfter("//").substringBefore('?')) + "  ", color = Colors.text, fontSize = 18.sp)
            Text(it.user, color = Colors.accent, fontSize = 22.sp)
        }
    }
    if (said.isNotEmpty()) SetStatus(said)
}
