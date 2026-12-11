package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import android.widget.Toast
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.SeriesDownload
import io.github.pedrubik2000.kumapie.lang.SharePeer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Share {
    fun copy(context: Context, meta: SavedEpisodes.Meta) = CopyWorker.copy(context, meta.copy(savedAt = System.currentTimeMillis()), null)

    fun series(context: Context, d: Discovery, title: Found, from: String?) { CoroutineScope(Dispatchers.Main).launch {
        val page = TitlePage(d, title)
        page.load()
        val peer = SharePeer.listed(context, fresh = false)
        val items = SeriesDownload.plan(page.episodes, from ?: page.next?.optString("id"), SharePeer.here(context), peer)
        val queued = SeriesDownload.queue(title, items, { id, n -> page.best(id, "${title.name} $n") }) { m, url -> CopyWorker.copy(context, m, url) }
        Toast.makeText(context, if (queued == 0) tr("Nothing to download") else tr("Downloading %d episodes", queued), Toast.LENGTH_SHORT).show()
    } }
}
