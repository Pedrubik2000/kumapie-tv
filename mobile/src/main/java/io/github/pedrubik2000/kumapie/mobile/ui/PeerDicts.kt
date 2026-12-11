package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.DictTake
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PeerDicts(dicts: YomitanDictionaries, settings: Settings) {
    val peer = remember { DeviceSync.with(settings) } ?: return
    val me = Progress.of(androidx.compose.ui.platform.LocalContext.current).device
    val address = DeviceSync.withPort(peer.address)
    val scope = rememberCoroutineScope()
    val mine by dicts.all.collectAsState()
    var theirs by remember { mutableStateOf(emptyList<ShareClient.Dict>()) }
    var taking by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableStateOf(0) }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { theirs = withContext(Dispatchers.IO) { runCatching { ShareClient.list(address, me, peer.secret).dicts }.getOrDefault(emptyList()) } }
    val todo = DictTake.missing(mine, theirs)
    if (todo.isEmpty() && said.isEmpty()) return
    CapsLabel(tr("On %s", peer.name), Modifier.padding(top = 8.dp), Colors.dim)
    todo.forEachIndexed { i, d ->
        Row(Modifier.background(block(if (i % 2 == 0) 6 else 3)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.title, fontSize = 15.sp, color = Colors.text)
                Text("%.1f MB".format(d.size / 1e6), fontSize = 12.sp, color = Colors.dim)
            }
            LookButton(enabled = taking == null, onClick = {
                taking = d.folder; percent = 0; said = ""
                scope.launch {
                    said = withContext(Dispatchers.IO) {
                        runCatching { DictTake.take(dicts, address, me, peer.secret, d, theirs) { got, total -> percent = if (total > 0) (got * 100 / total).toInt().coerceAtMost(99) else 0 } }
                            .fold({ tr("%s: taken", d.title) }, { tr("Couldn't take %1\$s: %2\$s", d.title, it.message) })
                    }
                    taking = null
                }
            }) { CapsText(if (taking == d.folder) "$percent%" else tr("Take")) }
        }
    }
    if (said.isNotEmpty()) Text(said, fontSize = 14.sp, color = Colors.dim)
}
