package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Found
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class EpisodeSource(
    private val store: SavedEpisodes?,
    private val peer: Peer?,
    private val remembered: (String) -> Map<String, String>?,
    private val lookup: suspend (Found, String, String) -> Map<String, String>?,
    private val fileUrl: (File) -> String = { it.toPath().toUri().toASCIIString() },
) {
    interface Peer {
        suspend fun listed(fresh: Boolean): Map<String, SavedEpisodes.Meta>
        fun fileUrl(id: String): String?
    }

    fun query(title: Found, id: String, name: String) =
        mapOf("lang" to "ja", "type" to title.type, "id" to id, "title" to name, "show" to title.name, "file" to "")

    fun saved(query: Map<String, String>): Map<String, String>? = store?.file(query.getValue("id"))?.let { query + ("url" to fileUrl(it)) }

    fun onPeer(query: Map<String, String>): Map<String, String>? = peer?.fileUrl(query.getValue("id"))?.let { query + ("url" to it) }

    suspend fun nearby(query: Map<String, String>): Map<String, String>? {
        val id = query.getValue("id")
        return withContext(Dispatchers.IO) { saved(query) }
            ?: peer?.takeIf { id in it.listed(false) }?.let { onPeer(query) }
            ?: remembered(id)?.takeIf { !ours(it["url"]) }
    }

    suspend fun lookup(title: Found, query: Map<String, String>) = lookup(title, query.getValue("id"), query["title"].orEmpty())

    suspend fun find(title: Found, query: Map<String, String>) = nearby(query) ?: lookup(title, query)

    suspend fun after(failed: Map<String, String>): Map<String, String>? {
        val id = failed["id"]?.takeIf { ours(failed["url"]) } ?: return null
        return remembered(id)?.takeIf { !ours(it["url"]) }
            ?: lookup(Found(Addons.titleOf(id), failed["type"] ?: "series", failed["show"].orEmpty(), "", ""), id, failed["title"].orEmpty())
    }

    companion object {
        fun ours(url: String?) = url != null && (url.startsWith("file:") || "/share/file?" in url)
    }
}
