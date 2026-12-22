package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AudioSources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kumahub.srs.hub.relayHachidori
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kumahub.srs.FilePeerPrefs
import kumahub.srs.HubScan
import kumahub.srs.PeerSync
import kumahub.srs.SyncProtocol
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.lang.ShareRoutes
import io.github.pedrubik2000.kumapie.lang.SyncParts
import org.json.JSONObject
import java.io.File

object PcSync {
    private const val EVERY_MS = 15 * 60_000L
    private const val POLL_MS = 5_000L
    private const val CHECK_MS = 5_000L
    private const val WAIT_MS = 3 * 60_000L

    private val prefs = FilePeerPrefs(File(android.content.Context.dataDir, "sync/peer.properties"))
    val prefsForHub: kumahub.srs.PeerPrefs get() = prefs
    private fun newPeer(media: (() -> File)?) = PeerSync(prefs, { Store.srs }, "PC", SyncProtocol.KUMAPIE, { android.util.Log.i("kumapie", it) }, ::addProgress, ::took, media = media)
    val peer = newPeer(null).also {
        if (prefs.get(PeerSync.DEVICE_NAME).isNullOrBlank()) prefs.put(PeerSync.DEVICE_NAME, SyncProtocol.deviceName(SyncProtocol.KUMAPIE, System.getenv("COMPUTERNAME") ?: "PC"))
    }
    private val carded by lazy { newPeer { Store.mediaDir } }

    private fun syncing(): PeerSync = prefs.get(PeerSync.SECRET)
        ?.takeIf { peer.paired() && io.github.pedrubik2000.kumapie.lang.hubTakesCards(peer.hub(), peer.deviceName(), it) { m -> android.util.Log.i("kumapie", m) } }
        ?.let { carded } ?: peer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val asks = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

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

    private val parts by lazy {
        val prefs = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs
        SyncParts(prefs, Store.progress, File(android.content.Context.dataDir, "sync/settings.json"), { peer.deviceName() }, personal = PcDicts.yomitan.personal)
    }

    private fun shared(): String = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs.all
        .filterKeys { io.github.pedrubik2000.kumapie.lang.SettingsSync.name(it) != null }.toSortedMap().toString()

    private fun addProgress(req: JSONObject) {
        parts.putAll(req, own = true)
        req.optJSONObject("carded")?.optJSONObject(req.optString("device"))?.put("anki", org.json.JSONArray(KnownSources.anki.sorted()))
    }

    var taken by mutableStateOf(0)
        private set

    private fun took(answer: JSONObject) {
        val before = Settings(android.content.Context()).prefs.getString(AudioSources.KEY, null)
        parts.takeAll(answer)
        taken++
        io.github.pedrubik2000.kumapie.ui.Colors.accent = io.github.pedrubik2000.kumapie.ui.accentPreset(Settings(android.content.Context()).accent).color
        PcHub.follow()
        CardsTo.refresh()
        val after = Settings(android.content.Context()).prefs.getString(AudioSources.KEY, null)
        if (after != null && after != before && Hd.ready) Hd.updateAudio(after)
    }

    private fun said(): String = peer.status()
        .replace("tap to pair", "use Pair below").replace("tap Allow", "allow").replace("then tap here again", "then click Pair again")

    fun start() {
        val aniList = AniListSync(io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs)
        scope.launch {
            while (true) {
                if (aniList.waiting() > 0) aniList.retry()
                delay(EVERY_MS)
            }
        }
        scope.launch { for (ask in asks) sync() }
        scope.launch {
            var last = 0L
            var seen = runCatching { shared() }.getOrDefault("")
            while (true) {
                val now = runCatching { shared() }.getOrDefault(seen)
                if (peer.paired() && (now != seen || System.currentTimeMillis() - last >= EVERY_MS)) { seen = now; last = System.currentTimeMillis(); syncNow() }
                delay(CHECK_MS)
            }
        }
    }

    suspend fun find(): String? = withContext(Dispatchers.IO) { HubScan.find().firstOrNull() }

    fun pair(address: String, setup: Boolean = false, done: (String?) -> Unit = {}) {
        scope.launch {
            if (running.get() > 0) { show(tr("Syncing, try again in a moment")); done(tr("Syncing, try again in a moment")); return@launch }
            var error: String? = tr("Pairing did not finish")
            try { working {
                val until = System.currentTimeMillis() + WAIT_MS
                val hub = address.trim().let { if (':' in it) it else "$it:${HubScan.PORT}" }
                val transfer = if (setup) SetupTransfer(hub, peer.deviceName()) else null
                while (true) {
                    when (val s = transfer?.poll(peer::adopt) ?: peer.pair(hub)) {
                        is PeerSync.PairState.Paired -> { show(tr("Paired with %s. Syncing…", s.name)); syncing().sync(); error = null; break }
                        is PeerSync.PairState.Waiting -> show(tr("On the other device, allow %1\$s (code %2\$s)", peer.deviceName(), s.code))
                        is PeerSync.PairState.Failed -> { show(s.why); error = s.why; return@working }
                    }
                    if (System.currentTimeMillis() > until) { error = tr("Nobody allowed %s on the other device. Pair again.", peer.deviceName()); show(error); return@working }
                    delay(POLL_MS)
                }
            } } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; error = e.message ?: e.toString() }
            finally { withContext(NonCancellable) { show() } }
            withContext(Dispatchers.Main) { done(error) }
        }
    }

    fun syncNow() { asks.trySend(Unit) }

    private suspend fun sync() {
        try { working { syncing().sync() } } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; System.err.println("sync: $e") } finally { withContext(NonCancellable) { show() } }
    }
}

object PcHub {
    private const val KEY = "pc_is_hub"
    private const val TABLET = "hub_before"
    private val prefs = android.content.Context().getSharedPreferences("kumapie", 0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val SAVED = listOf(PeerSync.HUB, PeerSync.SECRET, PeerSync.NAME, PeerSync.HUB_APP)
    @Volatile private var hub: kumahub.srs.hub.LocalHub? = null
    private val setup = kumahub.setup.SetupHost()

    var on by mutableStateOf(prefs.getBoolean(KEY, true))
        private set

    val addresses: List<String> get() = HubScan.localAddresses().map { "$it:${HubScan.PORT}" }

    val rig: List<Int>? = System.getProperty("kumapie.rig")?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 2 }
    private val loopback get() = "127.0.0.1:${rig?.first() ?: HubScan.PORT}"

    fun start() { if (on) scope.launch { opened() } }

    private suspend fun opened() {
        runCatching { open() }.onFailure {
            android.util.Log.w("kumapie", "hub: $it")
            hub?.stop(); hub = null
            prefs.edit().putBoolean(KEY, false).apply()
            withContext(Dispatchers.Main) { on = false }
        }
    }

    private const val LAN = "hub_lan"
    private val storeFile get() = File(android.content.Context.dataDir, "hub/store.json")

    var lanOpen by mutableStateOf(false)
        private set

    private fun othersPaired(): Boolean = runCatching {
        JSONObject(storeFile.readText()).optJSONObject("peers")?.keys()?.asSequence().orEmpty()
            .any { it != PcSync.peer.deviceName() && !it.endsWith(kumahub.srs.hub.HubServer.SIBLING) }
    }.getOrDefault(false)

    private fun lanWanted() = prefs.getBoolean(LAN, false) || othersPaired() || Firewall.allowed()

    fun openLan() {
        prefs.edit().putBoolean(LAN, true).apply()
        if (on && !lanOpen) scope.launch { hub?.stop(); hub = null; opened() }
    }

    fun follow() { hub?.let { PcDictFollow.poke(it.store) } }

    private fun open() {
        if (hub != null) return
        val lan = rig == null && lanWanted()
        android.util.Log.i("kumapie", "hub: listening on " + if (lan) "the network" else "this PC only (no device paired, no firewall rule yet)")
        val h = kumahub.srs.hub.LocalHub(storeFile, PcSync.peer.deviceName(), SyncProtocol.KUMAPIE, port = rig?.first() ?: kumahub.srs.hub.HubServer.PORT, bind = if (lan) null else java.net.InetAddress.getLoopbackAddress(),
            log = { android.util.Log.i("kumapie", it) }, changed = { PcSync.syncNow(); follow() },
            cards = kumahub.srs.hub.CardHub({ Store.srs }, { Store.mediaDir }, { android.util.Log.i("kumapie", it) }) { kotlin.concurrent.thread(isDaemon = true) { runCatching { Store.own.ranks?.fill() } }; Store.own.limits() },
            setup = { device, secrets, sig, body -> setup.serve(secrets, device, sig, body) { kumahub.setup.SetupCopy.read(io.github.pedrubik2000.kumapie.lang.SetupParts.build(io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs.all)) } })
        ShareRoutes.add(h.server, Japanese.context, System.getenv("COMPUTERNAME") ?: "PC", LocalFiles::shared, PcShare.store,
            origin = { f -> io.github.pedrubik2000.kumapie.lang.DictFollow.origin(prefs, PcSync.peer.deviceName(), f) })
        io.github.pedrubik2000.kumapie.lang.HubAnki.add(h.server) { fields, tags, media -> check(CardsTo.anki) { tr("Anki is off on the PC: choose Cards go to Anki there.") }; CardsTo.send(fields, tags, media) }
        io.github.pedrubik2000.kumapie.lang.HubReports.add(h.server) { PcPlays.reports }
        h.server.relayHachidori()
        h.start()
        hub = h
        lanOpen = lan
        if (!(PcSync.peer.paired() && PcSync.peer.hub() == loopback && h.store.secretOf(PcSync.peer.deviceName()) == PcSync.prefsForHub.get(PeerSync.SECRET))) h.join(PcSync.peer)
        PcSync.syncNow()
    }

    fun snapshot(): Map<String, String?> {
        val p = PcSync.prefsForHub
        return (SAVED + listOf(PeerSync.PAIRED, PeerSync.PENDING_HUB, PeerSync.PENDING_SECRET)).flatMap { listOf(it, "$TABLET.$it") }.associateWith { p.get(it) } + (KEY to on.toString())
    }

    fun restore(was: Map<String, String?>) {
        scope.launch {
            hub?.stop(); hub = null
            val p = PcSync.prefsForHub
            was.forEach { (k, v) -> if (k != KEY) p.put(k, v) }
            val hubAt = was[PeerSync.HUB]; val secret = was[PeerSync.SECRET]
            if (was[PeerSync.PAIRED] == "true" && hubAt != null && secret != null) {
                PcSync.peer.adopt(hubAt, secret, was[PeerSync.NAME] ?: "kumapie", was[PeerSync.HUB_APP])
                p.put(PeerSync.PENDING_HUB, was[PeerSync.PENDING_HUB]); p.put(PeerSync.PENDING_SECRET, was[PeerSync.PENDING_SECRET])
            }
            val wasOn = was[KEY] == "true"
            prefs.edit().putBoolean(KEY, wasOn).apply()
            withContext(Dispatchers.Main) { on = wasOn }
            if (wasOn) opened() else PcSync.syncNow()
        }
    }

    fun turnOn(lan: Boolean = false) {
        if (lan) prefs.edit().putBoolean(LAN, true).apply()
        if (on) { if (lan) openLan(); return }
        on = true
        scope.launch {
            val p = PcSync.prefsForHub
            val keep = PcSync.peer.paired() && PcSync.peer.hub() != loopback
            for (k in SAVED) p.put("$TABLET.$k", if (keep) p.get(k) else null)
            prefs.edit().putBoolean(KEY, true).apply()
            opened()
        }
    }

    fun turnOff() {
        if (!on) return
        on = false
        scope.launch {
            hub?.stop()
            hub = null
            lanOpen = false
            prefs.edit().putBoolean(KEY, false).apply()
            val p = PcSync.prefsForHub
            val back = SAVED.associateWith { p.get("$TABLET.$it") }
            val address = back[PeerSync.HUB]
            val secret = back[PeerSync.SECRET]
            if (address != null && secret != null) PcSync.peer.adopt(address, secret, back[PeerSync.NAME] ?: "kumapie", back[PeerSync.HUB_APP])
            else p.put(PeerSync.PAIRED, "false")
            PcSync.syncNow()
        }
    }

    val relay: io.github.pedrubik2000.kumapie.lang.ShareRelay? get() = hub?.let { io.github.pedrubik2000.kumapie.lang.ShareRelay(it.store) }
    fun asked(): List<kumahub.srs.hub.HubServer.Asking> = hub?.server?.asked().orEmpty()
    fun allow(device: String) { asked().firstOrNull { it.device == device }?.let { setup.grant(it.device, it.pub) }; hub?.allow(device) }
    fun deny(device: String) { hub?.server?.deny(device) }
    fun paired(): List<String> = hub?.store?.let { s -> (s.peers() - PcSync.peer.deviceName()).filter { s.secretOf(it) != null }.sorted() }.orEmpty()
    fun forget(device: String) { if (device != PcSync.peer.deviceName()) hub?.store?.removePeer(device) }
    fun main(): Pair<String, String>? = if (on) hub?.server?.localPort?.takeIf { it > 0 }?.let { "127.0.0.1:$it" to PcSync.peer.deviceName() }
        else PcSync.peer.takeIf { it.paired() }?.let { it.hub() to PcSync.prefsForHub.get(PeerSync.NAME).orEmpty() }
    fun mainApp(): String = if (on) SyncProtocol.KUMAPIE else PcSync.prefsForHub.get(PeerSync.HUB_APP)?.ifBlank { null } ?: SyncProtocol.KUMAPIE
    fun sibling(secret: String): Pair<String, String> = registered(secret).also { (_, name) ->
        io.github.pedrubik2000.kumapie.lang.SettingsPull.keep(io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs, name, secret)
    }

    private fun registered(secret: String): Pair<String, String> {
        require(secret.length in 32..256) { "secret: 32 to 256 characters" }
        val me = PcSync.peer.deviceName()
        if (!on) {
            val mine = PcSync.prefsForHub.get(PeerSync.SECRET)?.takeIf { PcSync.peer.paired() } ?: error("no main hub")
            return PcSync.peer.hub() to PeerSync.registerSibling(PcSync.peer.hub(), me, mine, secret)
        }
        val h = hub ?: error("the hub is not running")
        val name = me + kumahub.srs.hub.HubServer.SIBLING
        h.store.removePeer(name); h.store.addPeer(name, secret)
        return (main()?.first ?: error("the hub is not running")) to name
    }
}

object Firewall {
    private const val RULE = "kumapie hub"

    private const val RULES = "SYSTEM\\CurrentControlSet\\Services\\SharedAccess\\Parameters\\FirewallPolicy\\FirewallRules"

    fun ruled(rules: Collection<Any?>): Boolean = rules.any { r -> (r as? String)?.let { "|Name=$RULE|" in it && "|Action=Allow|" in it && "|Active=TRUE|" in it } == true }

    fun allowed(): Boolean = runCatching {
        ruled(com.sun.jna.platform.win32.Advapi32Util.registryGetValues(com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE, RULES).values)
    }.getOrElse { asked() }

    private fun asked(): Boolean = runCatching {
        ProcessBuilder("netsh", "advfirewall", "firewall", "show", "rule", "name=$RULE").redirectErrorStream(true).start()
            .let { p -> p.inputStream.readAllBytes(); p.waitFor() == 0 }
    }.getOrDefault(false)

    fun allow() {
        val exe = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("kumapie.exe", ignoreCase = true) }?.let { " & netsh advfirewall firewall add rule name=\"$RULE\" dir=in action=allow program=\"$it\" profile=private" }.orEmpty()
        com.sun.jna.platform.win32.Shell32.INSTANCE.ShellExecute(null, "runas", "cmd.exe",
            "/c netsh advfirewall firewall delete rule name=\"$RULE\" & netsh advfirewall firewall add rule name=\"$RULE\" dir=in action=allow protocol=TCP localport=${HubScan.PORT} profile=private$exe", null, 0)
    }
}
