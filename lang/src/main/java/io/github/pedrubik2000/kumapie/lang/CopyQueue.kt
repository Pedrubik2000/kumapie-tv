package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Found
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject
import java.io.IOException
import java.util.TreeSet

object SeriesDownload {
    class Item(val id: String, val number: Int, val peer: SavedEpisodes.Meta?)

    fun plan(episodes: List<JSONObject>, next: String?, here: Set<String>, peer: Map<String, SavedEpisodes.Meta>): List<Item> =
        SharePick.series(episodes.map { it.getString("id") }, next, here).map { id -> Item(id, episodes.firstOrNull { it.getString("id") == id }?.optInt("number") ?: 0, peer[id]) }

    suspend fun queue(title: Found, items: List<Item>, best: suspend (String, Int) -> Map<String, String>?, add: (SavedEpisodes.Meta, String?) -> Unit): Int {
        var queued = 0
        items.forEach { item ->
            val at = System.currentTimeMillis()
            item.peer?.let { add(it.copy(savedAt = at), null); queued++; return@forEach }
            val q = runCatching { best(item.id, item.number) }.getOrNull() ?: return@forEach
            val url = q["url"]?.takeIf { it.startsWith("http") } ?: return@forEach
            add(SavedEpisodes.Meta(item.id, title.id, title.name, item.number, 0, at, SavedEpisodes.safeExt(q["file"].orEmpty().substringAfterLast('.', "mkv"))), url)
            queued++
        }
        return queued
    }
}

class CopyQueue(private val waitMs: Long = 500L) {
    sealed interface End
    data object Done : End
    data object NoSpace : End
    data class Again(val fails: Int) : End
    data object Failed : End

    private val waiting = TreeSet<Long>()
    private val queued = HashSet<String>()
    private val one = Mutex()
    private var last = 0L

    fun add(id: String): Long? = synchronized(queued) {
        if (!queued.add(id)) return null
        last = maxOf(System.nanoTime(), last + 1)
        synchronized(waiting) { waiting.add(last) }
        last
    }

    fun drop(id: String) = synchronized(queued) { queued.remove(id) }

    fun busy(): Boolean = synchronized(queued) { queued.isNotEmpty() }

    suspend fun <T> inTurn(turn: Long, block: suspend () -> T): T {
        synchronized(waiting) { waiting.add(turn) }
        try {
            while (synchronized(waiting) { waiting.first() } != turn || !one.tryLock()) delay(waitMs)
            return try { block() } finally { one.unlock() }
        } finally { synchronized(waiting) { waiting.remove(turn) } }
    }

    companion object {
        const val RETRIES = 5

        fun attempt(fails: Int, download: () -> Unit): End = try {
            download()
            Done
        } catch (_: NotEnoughSpace) {
            NoSpace
        } catch (_: IOException) {
            if (fails + 1 < RETRIES) Again(fails + 1) else Failed
        }

        suspend fun waitForSpace(store: SavedEpisodes, everyMs: Long) { while (store.freeBytes() < ShareClient.MIN_FREE) delay(everyMs) }
    }
}
