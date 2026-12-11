package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.fileUsed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object SharePeer {
    private const val LIST_WAIT_MS = 2_500L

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
        override fun fileUrl(id: String) = peer(context)?.let { SharePick.fileUrl(address(it), id) }
    }, Settings(context).prefs::fileUsed, { f, id, name -> d?.let { runCatching { TitlePage(it, f).best(id, name) }.getOrNull() } }) { Uri.fromFile(it).toString() }

    fun deleteWatched(context: Context, open: String? = null) {
        val prefs = Settings(context).prefs
        if (!prefs.getBoolean(DeleteWatched.KEY, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { DeleteWatched.run(SavedEpisodes.of(context), prefs.getString(SeenMarks.KEY, null), System.currentTimeMillis(), setOfNotNull(open)) }
        }
    }
}
