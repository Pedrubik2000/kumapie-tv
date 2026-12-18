package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.DictFollow
import io.github.pedrubik2000.kumapie.lang.ShareRelay
import kumahub.srs.hub.HubStore
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object PcDictFollow {
    private val pool = Executors.newSingleThreadExecutor { Thread(it, "dict-follow").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val queued = AtomicBoolean()

    fun poke(hub: HubStore) {
        if (queued.compareAndSet(false, true)) pool.execute { queued.set(false); runCatching { run(hub) }.onFailure { android.util.Log.i("kumapie", "dictionaries: $it") } }
    }

    private fun run(hub: HubStore) {
        val prefs = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs
        val dicts = PcDicts.yomitan
        val log = { line: String -> android.util.Log.i("kumapie", line); Unit }
        DictFollow.tidy(DictFollow.store(dicts), prefs, log = log)
        val relay = PcHub.rig?.let { ShareRelay(hub, it.last()) } ?: ShareRelay(hub)
        for (device in (hub.peers() - hub.hubName).filterNot { it.endsWith(kumahub.srs.hub.HubServer.SIBLING) }) {
            val (address, secret) = relay.reach(device) ?: continue
            runCatching { DictFollow.pass(dicts, prefs, address, hub.hubName, secret, device, log) }.onFailure { log("dictionaries: $device not asked now: ${it.message}") }
        }
    }
}
