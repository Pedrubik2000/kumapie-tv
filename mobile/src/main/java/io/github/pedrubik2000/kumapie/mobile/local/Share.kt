package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import android.widget.Toast
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.SharePeer
import io.github.pedrubik2000.kumapie.lang.SharePick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Share {
    fun copy(context: Context, meta: SavedEpisodes.Meta) = CopyWorker.copy(context, meta.copy(savedAt = System.currentTimeMillis()), null)

    fun series(context: Context, d: Discovery, title: Found, from: String?) { CoroutineScope(Dispatchers.Main).launch {
        val page = TitlePage(d, title)
        page.load()
        val eps = page.episodes
        val peer = SharePeer.listed(context, fresh = false)
        val ids = SharePick.series(eps.map { it.getString("id") }, from ?: page.next?.optString("id"), SharePeer.here(context))
        var queued = 0
        ids.forEach { id ->
            val n = eps.firstOrNull { it.getString("id") == id }?.optInt("number") ?: 0
            val meta = SavedEpisodes.Meta(id, title.id, title.name, n, 0, System.currentTimeMillis(), "mkv")
            peer[id]?.let { copy(context, it); queued++; return@forEach }
            val q = runCatching { page.best(id, "${title.name} $n") }.getOrNull() ?: return@forEach
            val url = q["url"]?.takeIf { it.startsWith("http") } ?: return@forEach
            CopyWorker.copy(context, meta.copy(ext = SavedEpisodes.safeExt(q["file"].orEmpty().substringAfterLast('.', "mkv"))), url)
            queued++
        }
        Toast.makeText(context, if (queued == 0) tr("Nothing to download") else tr("Downloading %d episodes", queued), Toast.LENGTH_SHORT).show()
    } }
}
