package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.lang.DeleteWatched
import io.github.pedrubik2000.kumapie.lang.NotEnoughSpace
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.ShareClient
import io.github.pedrubik2000.kumapie.lang.SharePick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

object PcShare {
    private const val COPY_TRIES = 5
    private const val SPACE_CHECK_MS = 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val one = Mutex()
    private val queued = HashSet<String>()
    val store by lazy { SavedEpisodes.of(Japanese.context) }
    var said by mutableStateOf("")

    fun pick(title: Found, id: String, name: String): Map<String, String>? = store.file(id)?.let {
        mapOf("lang" to "ja", "type" to title.type, "id" to id, "title" to name, "show" to title.name, "file" to "", "url" to it.toURI().toString())
    }

    fun ours(url: String?) = url?.startsWith("file:") == true

    private fun copy(meta: SavedEpisodes.Meta, url: String) {
        if (!synchronized(queued) { queued.add(meta.id) }) return
        scope.launch { one.withLock { try { run(meta, url) } finally { synchronized(queued) { queued.remove(meta.id) } } } }
    }

    private suspend fun run(meta: SavedEpisodes.Meta, url: String) {
        var tries = 0
        while (tries < COPY_TRIES) {
            try {
                ShareClient.download(store, meta, ShareClient.fromUrl(url))
                return
            } catch (_: NotEnoughSpace) {
                said = "Not enough space: copies wait for free space"
                while (store.freeBytes() < ShareClient.MIN_FREE) delay(SPACE_CHECK_MS)
                said = ""
            } catch (_: IOException) {
                delay(2_000L shl tries++)
            }
        }
        said = "Couldn't copy ${meta.show} ${meta.number}"
    }

    fun series(d: Discovery, title: Found, from: String?) { scope.launch {
        val page = TitlePage(d, title)
        page.load()
        val eps = page.episodes
        var count = 0
        SharePick.series(eps.map { it.getString("id") }, from ?: page.next?.optString("id"), store.list().map { it.id }.toSet()).forEach { id ->
            val n = eps.firstOrNull { it.getString("id") == id }?.optInt("number") ?: 0
            val q = runCatching { page.best(id, pickName(title.name, n)) }.getOrNull() ?: return@forEach
            val url = q["url"]?.takeIf { it.startsWith("http") } ?: return@forEach
            copy(SavedEpisodes.Meta(id, title.id, title.name, n, 0, System.currentTimeMillis(), SavedEpisodes.safeExt(q["file"].orEmpty().substringAfterLast('.', "mkv"))), url)
            count++
        }
        said = if (count == 0) "Nothing to download" else "Downloading $count episodes"
    } }

    fun deleteWatched(settings: Settings, open: String? = null) {
        if (!settings.prefs.getBoolean(DeleteWatched.KEY, true)) return
        scope.launch { runCatching { DeleteWatched.run(store, settings.prefs.getString(SeenMarks.KEY, null), System.currentTimeMillis(), setOfNotNull(open)) } }
    }
}
