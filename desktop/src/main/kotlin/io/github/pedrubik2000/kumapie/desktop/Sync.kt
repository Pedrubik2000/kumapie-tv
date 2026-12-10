package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kumahub.srs.FilePeerPrefs
import kumahub.srs.HubScan
import kumahub.srs.PeerSync
import kumahub.srs.SyncProtocol
import java.io.File

object PcSync {
    private const val EVERY_MS = 15 * 60_000L
    private const val POLL_MS = 5_000L
    private const val WAIT_MS = 3 * 60_000L

    private val prefs = FilePeerPrefs(File(android.content.Context.dataDir, "sync/peer.properties"))
    val peer = PeerSync(prefs, { Store.srs }, "PC", SyncProtocol.KUMAPIE) { android.util.Log.i("kumapie", it) }.also {
        if (prefs.get(PeerSync.DEVICE_NAME).isNullOrBlank()) prefs.put(PeerSync.DEVICE_NAME, SyncProtocol.deviceName(SyncProtocol.KUMAPIE, System.getenv("COMPUTERNAME") ?: "PC"))
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var status by mutableStateOf(said())
        private set
    var busy by mutableStateOf(false)
        private set

    private fun said(): String = peer.status().replace("tap", "click")

    fun start() {
        scope.launch { while (true) { if (peer.paired()) syncNow(); delay(EVERY_MS) } }
    }

    suspend fun find(): String? = withContext(Dispatchers.IO) { HubScan.find().firstOrNull() }

    fun pair(address: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val until = System.currentTimeMillis() + WAIT_MS
                while (true) {
                    when (val s = peer.pair(address.trim().let { if (':' in it) it else "$it:${HubScan.PORT}" })) {
                        is PeerSync.PairState.Paired -> { status = "Paired with ${s.name}. Syncing…"; peer.sync(); break }
                        is PeerSync.PairState.Waiting -> status = "On the tablet, allow ${peer.deviceName()} (code ${s.code})"
                        is PeerSync.PairState.Failed -> { status = s.why; break }
                    }
                    if (System.currentTimeMillis() > until) { status = "Nobody allowed ${peer.deviceName()} on the tablet. Pair again."; break }
                    delay(POLL_MS)
                }
            } finally {
                busy = false
                if (peer.paired()) status = said()
            }
        }
    }

    fun syncNow() {
        scope.launch {
            busy = true
            try { peer.sync() } finally { status = said(); busy = false }
        }
    }
}
