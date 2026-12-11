package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.Settings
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

    @Volatile private var last: Map<String, SavedEpisodes.Meta>? = null

    suspend fun listed(context: Context, fresh: Boolean = true): Map<String, SavedEpisodes.Meta> {
        if (!fresh) last?.let { return it }
        val p = peer(context) ?: return emptyMap()
        val ask = CoroutineScope(Dispatchers.IO).async { runCatching { ShareClient.list(address(p), me(context), p.secret).episodes.associateBy { it.id } }.getOrNull() }
        return withTimeoutOrNull(LIST_WAIT_MS) { ask.await() }.orEmpty().also { last = it }
    }

    suspend fun here(context: Context): Set<String> = withContext(Dispatchers.IO) { SavedEpisodes.of(context).list().map { it.id }.toSet() }

    fun headers(context: Context, url: String): Map<String, String> {
        if ("/share/" !in url) return emptyMap()
        val p = peer(context) ?: return emptyMap()
        return SharePick.signed(address(p), url, me(context), p.secret)
    }

    fun ours(url: String?) = url != null && (url.startsWith("file:") || "/share/file?" in url)

    fun base(title: Found, id: String, number: Int) =
        mapOf("lang" to "ja", "type" to title.type, "id" to id, "title" to "${title.name} $number", "show" to title.name, "file" to "")

    fun hereQuery(context: Context, base: Map<String, String>): Map<String, String>? =
        SavedEpisodes.of(context).file(base.getValue("id"))?.let { base + ("url" to Uri.fromFile(it).toString()) }

    fun peerQuery(context: Context, base: Map<String, String>): Map<String, String>? =
        peer(context)?.let { base + ("url" to SharePick.fileUrl(address(it), base.getValue("id"))) }

    suspend fun pick(context: Context, base: Map<String, String>): Map<String, String>? =
        withContext(Dispatchers.IO) { hereQuery(context, base) } ?: base.getValue("id").takeIf { it in listed(context, fresh = false) }?.let { peerQuery(context, base) }

    fun deleteWatched(context: Context, open: String? = null) {
        val prefs = Settings(context).prefs
        if (!prefs.getBoolean(DeleteWatched.KEY, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { DeleteWatched.run(SavedEpisodes.of(context), prefs.getString(SeenMarks.KEY, null), System.currentTimeMillis(), setOfNotNull(open)) }
        }
    }
}
