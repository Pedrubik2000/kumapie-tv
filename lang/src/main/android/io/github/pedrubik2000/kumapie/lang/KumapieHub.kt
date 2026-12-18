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

object KumapieHub {
    @Volatile var current: HubServer? = null
    private var store: HubStore? = null
    private var stored: File? = null

    @Synchronized fun store(context: Context): HubStore {
        val file = File(context.filesDir, "hub/store.json")
        store?.takeIf { stored == file }?.let { return it }
        return HubStore(file, Progress.of(context).device, Addons::titleOf, SrsCards.LOCAL, SyncProtocol.KUMAPIE, { Log.w("kumapie", it) })
            .also { migrate(Settings(context).prefs.getString(DeviceSync.PEERS, null), it); store = it; stored = file }
    }

    fun migrate(peers: String?, into: HubStore): Int {
        val all = runCatching { JSONObject(peers.orEmpty().ifEmpty { "{}" }) }.getOrDefault(JSONObject())
        return all.keys().asSequence().filter { into.secretOf(it) == null && all.optString(it).isNotEmpty() }.onEach { into.addPeer(it, all.getString(it)) }.count()
    }

    fun newServer(
        context: Context, store: HubStore, port: Int, bind: InetAddress?,
        gateRule: (String) -> HubServer.Reply? = { gate(context, it) },
        setupRule: (String?, List<String>, String?, ByteArray) -> HubServer.Reply = { d, secrets, sig, body -> setup(context, store, d, secrets, sig, body) },
        mergeRule: (JSONObject) -> JSONObject = { merge(context, store, it) },
    ): HubServer {
        lateinit var s: HubServer
        s = HubServer(store, port, bind, log = { runCatching { Log.i("kumapie", it) } }, gate = gateRule, setup = setupRule,
            tr = { tr(it) }, onChange = { mirror(s) }, merger = mergeRule,
            cards = kumahub.srs.hub.CardHub({ Cards.get(context).srs.own(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE).srs }, { CardMedia.dir(context) },
                { runCatching { Log.i("kumapie", it) } }) { Cards.get(context).srs.own(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE).let { o -> kotlin.concurrent.thread(isDaemon = true) { runCatching { o.ranks?.fill() } }; o.limits() } })
        HubReports.add(s) { File(context.filesDir, "reports") }
        current = s
        return s
    }

    fun mirror(s: HubServer) {
        DeviceSync.asking.value = s.asked().map { DeviceSync.Asking(it.device, it.secret, it.pub).also { a -> a.seen = it.seen } }
        DeviceSync.conflicts.value = s.conflicted()
    }

    fun gate(context: Context, path: String): HubServer.Reply? = when {
        DeviceSync.EMULATOR && QuickSync.peer(Settings(context)) == null -> HubServer.Reply(409, "emulator: device sync off".toByteArray())
        path == "/sync" && Playing.holds() -> HubServer.Reply(409, tr("Busy playing a video: it will sync later.").toByteArray())
        else -> null
    }

    fun setup(context: Context, store: HubStore, device: String?, secrets: List<String>, sig: String?, body: ByteArray): HubServer.Reply {
        val settings = Settings(context)
        val secret = secrets.firstOrNull { DeviceSync.verify(it, SetupBundle.signed(body), sig) } ?: secrets.firstOrNull()
        val a = SetupBundle.serve(secret, device, settings.prefs, body, sig, System.currentTimeMillis())
        if (a.status == 200 && device != null && secret != null) store.confirm(device, secret)
        return HubServer.Reply(a.status, a.body, a.sig)
    }

    fun allowed(context: Context, a: DeviceSync.Asking) {
        store(context).addPeer(a.device, a.secret)
        current?.deny(a.device)
    }

    fun dismiss(device: String) { current?.dismiss(device) }

    fun merge(context: Context, store: HubStore, req: JSONObject): JSONObject = runBlocking {
        DeviceSync.lock.withLock { merge(FilesSide(context), store, req) { DeviceSync.say(Settings(context), it) } }
    }

    internal fun merge(side: Exchange.Side, store: HubStore, req: JSONObject, say: (String) -> Unit): JSONObject {
        if (req.optString("app") != SyncProtocol.KUMAPIE) req.remove("cards")
        val plan = side.plan(req)
        store.merge(req)
        side.apply(plan, req)
        if (req.optJSONObject("cards")?.has("up") != true) req.remove("cards")
        say(tr("%1\$s %2\$s synced · took: %3\$s", DeviceSync.now(), plan.from, DeviceSync.moved(plan.counts)))
        val own = side.payload()
        return store.merge(own, since = req.optJSONObject("since")).put("moved", DeviceSync.counts(plan)).put("label", own.opt("label"))
    }
}
