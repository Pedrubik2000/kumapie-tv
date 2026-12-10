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
import org.json.JSONObject
import java.io.File

object PcSync {
    private const val EVERY_MS = 15 * 60_000L
    private const val POLL_MS = 5_000L
    private const val WAIT_MS = 3 * 60_000L

    private val prefs = FilePeerPrefs(File(android.content.Context.dataDir, "sync/peer.properties"))
    val peer = PeerSync(prefs, { Store.srs }, "PC", SyncProtocol.KUMAPIE, { android.util.Log.i("kumapie", it) }, ::addProgress, ::took).also {
        if (prefs.get(PeerSync.DEVICE_NAME).isNullOrBlank()) prefs.put(PeerSync.DEVICE_NAME, SyncProtocol.deviceName(SyncProtocol.KUMAPIE, System.getenv("COMPUTERNAME") ?: "PC"))
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var status by mutableStateOf(said())
        private set
    private val running = java.util.concurrent.atomic.AtomicInteger()
    var busy by mutableStateOf(false)
        private set

    private suspend fun show(line: String? = null) = withContext(Dispatchers.Main) { status = line ?: said(); busy = running.get() > 0 }

    private suspend fun <T> working(block: suspend () -> T): T {
        running.incrementAndGet(); show(status)
        try { return block() } finally { running.decrementAndGet() }
    }

    private fun addProgress(req: JSONObject) {
        val p = Store.progress
        p.parts().optJSONObject(p.device)?.let { req.put("progress", JSONObject().put(p.device, it)) }
    }

    private fun took(answer: JSONObject) {
        val p = Store.progress
        answer.optJSONObject("progress")?.takeIf { it.length() > 0 }?.let { theirs ->
            val parts = p.parts()
            val others = JSONObject()
            for (k in parts.keys()) if (k != p.device) others.put(k, parts.get(k))
            for (k in theirs.keys()) if (k != p.device) theirs.optJSONObject(k)?.let { others.put(k, it) }
            p.useOthers(others)
        }
    }

    private fun said(): String = peer.status()
        .replace("tap to pair", "use Pair below").replace("tap Allow", "allow").replace("then tap here again", "then click Pair again")

    fun start() {
        scope.launch { while (true) { if (peer.paired()) sync(); delay(EVERY_MS) } }
    }

    suspend fun find(): String? = withContext(Dispatchers.IO) { HubScan.find().firstOrNull() }

    fun pair(address: String) {
        scope.launch {
            if (running.get() > 0) { show("Syncing, try again in a moment"); return@launch }
            working {
                val until = System.currentTimeMillis() + WAIT_MS
                while (true) {
                    when (val s = peer.pair(address.trim().let { if (':' in it) it else "$it:${HubScan.PORT}" })) {
                        is PeerSync.PairState.Paired -> { show("Paired with ${s.name}. Syncing…"); peer.sync(); break }
                        is PeerSync.PairState.Waiting -> show("On the tablet, allow ${peer.deviceName()} (code ${s.code})")
                        is PeerSync.PairState.Failed -> { show(s.why); return@working }
                    }
                    if (System.currentTimeMillis() > until) { show("Nobody allowed ${peer.deviceName()} on the tablet. Pair again."); return@working }
                    delay(POLL_MS)
                }
            }
            show()
        }
    }

    fun syncNow() { scope.launch { sync() } }

    private suspend fun sync() { working { peer.sync() }; show() }
}

object PcHub {
    private const val KEY = "pc_is_hub"
    private const val TABLET = "hub_before"
    private val prefs = android.content.Context().getSharedPreferences("kumapie", 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var hub: kumahub.srs.hub.LocalHub? = null

    var on by mutableStateOf(prefs.getBoolean(KEY, false))
        private set

    val addresses: List<String> get() = HubScan.localAddresses().map { "$it:${HubScan.PORT}" }

    fun start() { if (on) scope.launch { open() } }

    private fun open() {
        val h = kumahub.srs.hub.LocalHub(File(android.content.Context.dataDir, "hub/store.json"), PcSync.peer.deviceName(), SyncProtocol.KUMAPIE,
            log = { android.util.Log.i("kumapie", it) }, changed = { PcSync.syncNow() })
        h.start()
        h.join(PcSync.peer)
        hub = h
        PcSync.syncNow()
    }

    fun turnOn() {
        if (on) return
        PcSync.peer.hub().takeUnless { it.startsWith("127.0.0.1") }?.let { prefs.edit().putString(TABLET, it).apply() }
        on = true
        prefs.edit().putBoolean(KEY, true).apply()
        scope.launch { runCatching { open() }.onFailure { android.util.Log.w("kumapie", "hub: $it"); on = false; prefs.edit().putBoolean(KEY, false).apply() } }
    }

    fun turnOff() {
        if (!on) return
        hub?.stop()
        hub = null
        on = false
        prefs.edit().putBoolean(KEY, false).apply()
        prefs.getString(TABLET, null)?.let { PcSync.pair(it) }
    }

    fun asked(): List<kumahub.srs.hub.HubServer.Asking> = hub?.server?.asked().orEmpty()
    fun allow(device: String) { hub?.allow(device) }
    fun deny(device: String) { hub?.server?.deny(device) }
}

object Firewall {
    private const val RULE = "kumapie hub"

    fun allowed(): Boolean = runCatching {
        ProcessBuilder("netsh", "advfirewall", "firewall", "show", "rule", "name=$RULE").redirectErrorStream(true).start()
            .let { p -> p.inputStream.readAllBytes(); p.waitFor() == 0 }
    }.getOrDefault(false)

    fun allow() {
        com.sun.jna.platform.win32.Shell32.INSTANCE.ShellExecute(null, "runas", "netsh",
            "advfirewall firewall add rule name=\"$RULE\" dir=in action=allow protocol=TCP localport=${HubScan.PORT} profile=private", null, 0)
    }
}
