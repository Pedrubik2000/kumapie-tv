package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import android.net.Uri
import android.widget.Toast
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeleteWatched
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.lang.SharePick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object Share {
    private const val LIST_WAIT_MS = 2_500L

    fun peer(context: Context): DeviceSync.Peer? = DeviceSync.with(Settings(context))

    private fun address(p: DeviceSync.Peer) = DeviceSync.withPort(p.address)

    private fun me(context: Context) = Progress.of(context).device

    suspend fun listed(context: Context): Map<String, SavedEpisodes.Meta> {
        val p = peer(context) ?: return emptyMap()
        val ask = CoroutineScope(Dispatchers.IO).async { runCatching { ShareClient.list(address(p), me(context), p.secret).episodes.associateBy { it.id } }.getOrNull() }
        return withTimeoutOrNull(LIST_WAIT_MS) { ask.await() }.orEmpty()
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
        withContext(Dispatchers.IO) { hereQuery(context, base) } ?: base.getValue("id").takeIf { it in listed(context) }?.let { peerQuery(context, base) }

    fun copy(context: Context, meta: SavedEpisodes.Meta) = CopyWorker.copy(context, meta.copy(savedAt = System.currentTimeMillis()), null)

    fun series(context: Context, d: Discovery, title: Found, from: String?) { CoroutineScope(Dispatchers.Main).launch {
        val page = TitlePage(d, title)
        page.load()
        val eps = page.episodes
        val peer = listed(context)
        val ids = SharePick.series(eps.map { it.getString("id") }, from ?: page.next?.optString("id"), here(context))
        Toast.makeText(context, if (ids.isEmpty()) tr("Nothing to download") else tr("Downloading %d episodes", ids.size), Toast.LENGTH_SHORT).show()
        ids.forEach { id ->
            val n = eps.firstOrNull { it.getString("id") == id }?.optInt("number") ?: 0
            val meta = SavedEpisodes.Meta(id, title.id, title.name, n, 0, System.currentTimeMillis(), "mkv")
            peer[id]?.let { return@forEach copy(context, it) }
            val q = runCatching { page.best(id, "${title.name} $n") }.getOrNull() ?: return@forEach
            val url = q["url"]?.takeIf { it.startsWith("http") } ?: return@forEach
            CopyWorker.copy(context, meta.copy(ext = SavedEpisodes.safeExt(q["file"].orEmpty().substringAfterLast('.', "mkv"))), url)
        }
    } }

    fun deleteWatched(context: Context, open: String? = null) {
        val prefs = Settings(context).prefs
        if (!prefs.getBoolean(DeleteWatched.KEY, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            val marks = SeenMarks.read(prefs.getString(SeenMarks.KEY, null)) - open.orEmpty()
            runCatching { DeleteWatched.run(SavedEpisodes.of(context), SeenMarks.write(marks), System.currentTimeMillis()) }
        }
    }
}
