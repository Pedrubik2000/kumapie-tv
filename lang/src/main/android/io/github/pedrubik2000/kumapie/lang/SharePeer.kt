package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.fileUsed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object SharePeer {
    private const val LIST_WAIT_MS = 2_500L
    private const val HUB = "share_hub"

    fun hub(context: Context): String? = Settings(context).prefs.getString(HUB, null)

    fun trustHub(context: Context, hub: String, secret: String) {
        val store = KumapieHub.store(context)
        val old = hub(context)
        if (old == hub && store.secretOf(hub) == secret) return
        if (old != null && old != hub) store.removePeer(old)
        if (store.secretOf(hub) != secret) { store.removePeer(hub); store.addPeer(hub, secret) }
        Settings(context).prefs.edit().putString(HUB, hub).apply()
    }

    fun forgetHub(context: Context) {
        hub(context)?.let { KumapieHub.store(context).removePeer(it) }
        Settings(context).prefs.edit().remove(HUB).apply()
    }

    fun mayMerge(context: Context, req: org.json.JSONObject): Boolean =
        req.optString("device").let { it.isNotEmpty() && it != hub(context) && it in KumapieHub.store(context).peers() }

    fun peer(context: Context): DeviceSync.Peer? = DeviceSync.with(Settings(context))

    private fun address(p: DeviceSync.Peer) = DeviceSync.withPort(p.address)

    private fun me(context: Context) = Progress.of(context).device

    private const val KEEP_MS = 60_000L
    @Volatile private var last: Pair<Long, Map<String, SavedEpisodes.Meta>>? = null

    suspend fun listed(context: Context, fresh: Boolean = true): Map<String, SavedEpisodes.Meta> {
        if (!fresh) last?.takeIf { System.currentTimeMillis() - it.first < KEEP_MS }?.let { return it.second }
        val p = peer(context) ?: return emptyMap()
        val ask = CoroutineScope(Dispatchers.IO).async { runCatching { ShareClient.list(address(p), me(context), p.secret).episodes.associateBy { it.id } }.getOrNull() }
        val got = withTimeoutOrNull(LIST_WAIT_MS) { ask.await() } ?: return emptyMap()
        last = System.currentTimeMillis() to got
        return got
    }

    suspend fun here(context: Context): Set<String> = withContext(Dispatchers.IO) { SavedEpisodes.of(context).list().map { it.id }.toSet() }

    fun headers(context: Context, url: String): Map<String, String> {
        if ("/share/" !in url) return emptyMap()
        val p = peer(context) ?: return emptyMap()
        return SharePick.signed(address(p), url, me(context), p.secret)
    }

    fun source(context: Context, d: Discovery? = null) = EpisodeSource(SavedEpisodes.of(context), object : EpisodeSource.Peer {
        override suspend fun listed(fresh: Boolean) = SharePeer.listed(context, fresh)
        override fun fileUrl(id: String) = peer(context)?.let { SharePick.fileUrl(address(it), id, last?.second?.get(id)?.device.orEmpty()) }
    }, Settings(context).prefs::fileUsed, { f, id, name -> d?.let { runCatching { TitlePage(it, f).best(id, name) }.getOrNull() } }) { Uri.fromFile(it).toString() }
}
