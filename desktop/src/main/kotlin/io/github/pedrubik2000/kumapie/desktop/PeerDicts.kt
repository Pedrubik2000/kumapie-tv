package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.lang.DictTake
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kumahub.srs.PeerSync

@Composable
internal fun PeerDicts() {
    val peer = PcSync.peer
    val secret = PcSync.prefsForHub.get(PeerSync.SECRET)
    if (!peer.paired() || secret.isNullOrBlank()) return
    if (DictsCopy.line.isNotEmpty()) Line(DictsCopy.line, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(bottom = 8.dp), maxLines = 3)
    val dicts = PcDicts.yomitan
    val scope = rememberCoroutineScope()
    val mine by dicts.all.collectAsState()
    var theirs by remember { mutableStateOf(emptyList<ShareClient.Dict>()) }
    var taking by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableStateOf(0) }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { theirs = withContext(Dispatchers.IO) { runCatching { ShareClient.list(peer.hub(), peer.deviceName(), secret).dicts }.getOrDefault(emptyList()) } }
    val todo = DictTake.missing(mine, theirs)
    if (todo.isEmpty() && said.isEmpty()) return
    Line("On ${PcSync.prefsForHub.get(PeerSync.NAME) ?: "Main kumapie"}", Look.mincho(16.sp), Modifier.padding(top = 18.dp, bottom = 6.dp))
    todo.forEachIndexed { i, d ->
        Row(Modifier.fillMaxWidth().background(block(if (i % 2 == 0) 6 else 3)).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f)) {
                Line(d.title, Look.body.copy(fontSize = 16.sp))
                Line("%.1f MB".format(d.size / 1e6), Look.body.copy(color = Look.muted, fontSize = 12.sp))
            }
            Button(if (taking == d.folder) "$percent%" else "Take") {
                if (taking == null) {
                    taking = d.folder; percent = 0; said = ""
                    scope.launch {
                        said = withContext(Dispatchers.IO) {
                            runCatching { DictTake.take(dicts, peer.hub(), peer.deviceName(), secret, d, theirs) { got, total -> percent = if (total > 0) (got * 100 / total).toInt().coerceAtMost(99) else 0 } }
                                .fold({ "${d.title}: taken" }, { "Couldn't take ${d.title}: ${it.message}" })
                        }
                        taking = null
                    }
                }
            }
        }
    }
    if (said.isNotEmpty()) Line(said, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp), maxLines = 3)
}

object DictsCopy {
    var line by mutableStateOf("")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var job: kotlinx.coroutines.Job? = null

    fun start() {
        if (job?.isActive == true) return
        val peer = PcSync.peer
        val secret = PcSync.prefsForHub.get(PeerSync.SECRET) ?: return
        val hub = peer.hub()
        val me = peer.deviceName()
        val dicts = PcDicts.yomitan
        job = scope.launch {
            runCatching {
                val theirs = ShareClient.list(hub, me, secret).dicts
                val todo = DictTake.missing(dicts.all.value, theirs)
                todo.forEachIndexed { i, d ->
                    line = "Copying dictionaries ${i + 1} of ${todo.size}: ${d.title}"
                    DictTake.take(dicts, hub, me, secret, d, theirs) { got, total -> line = "Copying dictionaries ${i + 1} of ${todo.size}: ${d.title} ${if (total > 0) (got * 100 / total).toInt().coerceAtMost(99) else 0}%" }
                }
                line = if (todo.isEmpty()) "" else "Dictionaries copied from ${PcSync.prefsForHub.get(PeerSync.NAME) ?: "your other device"}"
            }.onFailure { System.err.println("kumapie: dictionary copy: $it"); line = "Couldn't copy the dictionaries from ${PcSync.prefsForHub.get(PeerSync.NAME) ?: "your other device"}. Try again in Settings › Dictionaries." }
        }
    }
}
