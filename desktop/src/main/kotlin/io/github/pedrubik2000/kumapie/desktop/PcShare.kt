package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.lang.CopyQueue
import io.github.pedrubik2000.kumapie.lang.EpisodeSource
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.SeriesDownload
import io.github.pedrubik2000.kumapie.lang.ShareClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PcShare {
    private const val SPACE_CHECK_MS = 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = CopyQueue()
    val store by lazy { SavedEpisodes.of(Japanese.context) }
    var said by mutableStateOf("")

    fun source(addons: Discovery, settings: Settings) =
        EpisodeSource(store, null, settings.prefs::fileUsed, { f, id, name -> TitlePage(addons, f).run { loadKept(); best(id, name) } })

    private fun copy(meta: SavedEpisodes.Meta, url: String) {
        val turn = queue.add(meta.id) ?: return
        scope.launch { queue.inTurn(turn) { try { run(meta, url) } finally { queue.drop(meta.id) } } }
    }

    private suspend fun run(meta: SavedEpisodes.Meta, url: String) {
        var fails = 0
        while (true) when (val end = CopyQueue.attempt(fails) { ShareClient.download(store, meta, ShareClient.fromUrl(url)) }) {
            CopyQueue.Done -> return
            CopyQueue.NoSpace -> { said = "Not enough space: copies wait for free space"; CopyQueue.waitForSpace(store, SPACE_CHECK_MS); said = "" }
            else -> { delay(2_000L shl fails++); if (end == CopyQueue.Failed) { said = "Couldn't copy ${meta.show} ${meta.number}"; return } }
        }
    }

    fun series(d: Discovery, title: Found, from: String?) { scope.launch {
        val page = TitlePage(d, title)
        page.load()
        val items = SeriesDownload.plan(page.episodes, from ?: page.next?.optString("id"), store.list().map { it.id }.toSet(), emptyMap())
        val count = SeriesDownload.queue(title, items, { id, n -> page.best(id, pickName(title.name, n)) }) { m, url -> url?.let { copy(m, it) } }
        said = if (count == 0) "Nothing to download" else "Downloading $count episodes"
    } }
}
