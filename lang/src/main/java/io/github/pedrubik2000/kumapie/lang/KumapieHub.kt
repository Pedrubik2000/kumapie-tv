package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Playing
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.json.JSONObject
import java.io.File
import java.net.InetAddress

/**
 * kumapie as a sync hub on KumaHub's [HubServer] + [HubStore] (the HTTP, pairing, conflicts, secrets and the shared merge are the library's).
 * What stays kumapie's: this device's own state (progress, marks, known words, events, FSRS, streams) lives where [DeviceFiles] keeps it;
 * every `/sync` merges the request into the store, applies it to that state ([DeviceFile.plan] counts what moved: the 8 kinds), then
 * puts the device's own payload into the store, whose answer carries the lot. `/setup`, the 409s and the card rules are the hooks below.
 */
object KumapieHub {
    @Volatile var current: HubServer? = null
    private var store: HubStore? = null
    private var stored: File? = null

    /** The one store of this install (`files/hub/store.json`); the peers kumapie already knew (prefs `sync_peers`) are carried over at once. */
    @Synchronized fun store(context: Context): HubStore {
        val file = File(context.filesDir, "hub/store.json")
        store?.takeIf { stored == file }?.let { return it }
        return HubStore(file, Progress.of(context).device, Addons::titleOf, Cards.get(context).srs.person(), SyncProtocol.KUMAPIE, { Log.w("kumapie", it) })
            .also { migrate(Settings(context).prefs.getString(DeviceSync.PEERS, null), it); store = it; stored = file }
    }

    /** The one-time (and then idempotent) move of kumapie's own `device -> secret` map into the store: a peer the store already has is not touched. */
    fun migrate(peers: String?, into: HubStore): Int {
        val all = runCatching { JSONObject(peers.orEmpty().ifEmpty { "{}" }) }.getOrDefault(JSONObject())
        return all.keys().asSequence().filter { into.secretOf(it) == null && all.optString(it).isNotEmpty() }.onEach { into.addPeer(it, all.getString(it)) }.count()
    }

    fun server(context: Context, port: Int = DeviceSync.PORT, bind: InetAddress? = null): HubServer = newServer(context.applicationContext, store(context), port, bind)

    fun newServer(context: Context, store: HubStore, port: Int, bind: InetAddress?): HubServer {
        lateinit var s: HubServer
        s = HubServer(store, port, bind, log = { runCatching { Log.i("kumapie", it) } }, gate = { gate(context, it) }, setup = { d, secrets, sig, body -> setup(context, store, d, secrets, sig, body) },
            tr = { tr(it) }, onChange = { mirror(s) }, merger = { merge(context, store, it) })
        current = s
        return s
    }

    /** The prompts' lists (`DeviceSync.asking` / `conflicts`) follow the server. */
    fun mirror(s: HubServer) {
        DeviceSync.asking.value = s.asked().map { DeviceSync.Asking(it.device, it.secret, it.pub).also { a -> a.seen = it.seen } }
        DeviceSync.conflicts.value = s.conflicted()
    }

    /** Refusals before anything else: an emulator never device-syncs, a PC-synced device is not a hub, a video is playing. */
    fun gate(context: Context, path: String): HubServer.Reply? = when {
        DeviceSync.EMULATOR -> HubServer.Reply(409, "emulator: device sync off".toByteArray())
        Settings(context).server.isNotEmpty() -> HubServer.Reply(409, tr("This device syncs with its PC.").toByteArray())
        path == "/sync" && Playing.holds() -> HubServer.Reply(409, tr("Busy playing a video: it will sync later.").toByteArray())
        else -> null
    }

    /** `/setup` with whichever of the device's secrets signed it (a re-paired device may still use the old one); a good answer confirms that secret. */
    fun setup(context: Context, store: HubStore, device: String?, secrets: List<String>, sig: String?, body: ByteArray): HubServer.Reply {
        val settings = Settings(context)
        val secret = secrets.firstOrNull { DeviceSync.verify(it, SetupBundle.signed(body), sig) } ?: secrets.firstOrNull()
        val a = SetupBundle.serve(settings.server, secret, device, settings.prefs, body, sig, System.currentTimeMillis())
        if (a.status == 200 && device != null && secret != null) store.confirm(device, secret)
        return HubServer.Reply(a.status, a.body, a.sig)
    }

    /** The user allowed [a]: its secret is the store's (and kept in the prefs map too, for an older build), its prompt goes. */
    fun allowed(context: Context, a: DeviceSync.Asking) {
        store(context).addPeer(a.device, a.secret)
        current?.deny(a.device)
    }

    fun dismiss(device: String) { current?.dismiss(device) }

    /** One `/sync`: [DeviceFile.plan]'s counts (the 8 kinds, shown here and sent back as `moved`), the request merged by the store and applied here, then our own state into the store. */
    fun merge(context: Context, store: HubStore, req: JSONObject): JSONObject = runBlocking {
        DeviceSync.lock.withLock {
            if (req.optString("app") != SyncProtocol.KUMAPIE) req.remove("cards") // card backup is between kumapie devices only
            val t = LongArray(6).also { it[0] = System.nanoTime() }
            val files = DeviceSync.files(context)
            val plan = files.plan(req)
            t[1] = System.nanoTime()
            store.merge(req) // validates first: nothing here has changed yet if it throws
            t[2] = System.nanoTime()
            files.apply(plan, req, files.isNew(plan.from))
            t[3] = System.nanoTime()
            DeviceSync.say(Settings(context), tr("%1\$s %2\$s synced · took: %3\$s", DeviceSync.now(), plan.from, DeviceSync.moved(plan.counts)))
            val own = files.payload()
            t[4] = System.nanoTime()
            // the hub's label at the top, where kumapie clients read it (DeviceFiles.apply); HubStore keeps it only under devices
            store.merge(own, since = req.optJSONObject("since")).put("moved", DeviceSync.counts(plan)).put("label", own.opt("label")).also {
                t[5] = System.nanoTime()
                fun ms(i: Int) = (t[i] - t[i - 1]) / 1_000_000
                Log.i("kumapie", "hub timing: plan ${ms(1)}, store ${ms(2)}, apply ${ms(3)}, payload ${ms(4)}, store again ${ms(5)} ms")
                Log.i("kumapie", "hub timing detail: ${files.steps.take()} ms")
            }
        }
    }
}
