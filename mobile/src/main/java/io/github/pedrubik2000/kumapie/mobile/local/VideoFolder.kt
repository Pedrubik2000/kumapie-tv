package io.github.pedrubik2000.kumapie.mobile.local

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.AniListBrowse
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.mobile.local.VideoNames.Group
import io.github.pedrubik2000.kumapie.mobile.local.VideoNames.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
private const val FOLDER = "local_folder"
private const val MATCHES = "local_match"
private const val MISSES = "local_miss"
private const val ADDED = "local_saved"
private const val RETRY_MS = 7 * 24 * 3_600_000L

internal class VideoFolder(private val resolver: ContentResolver, private val settings: Settings) {
    private val prefs = settings.prefs
    var showFolder: Boolean? = null
    var tree by mutableStateOf(prefs.getString(FOLDER, null)?.let(Uri::parse))
        private set
    var revision by mutableStateOf(0)
        private set
    var groups by mutableStateOf(emptyList<Group>())
        private set
    var matches by mutableStateOf(emptyMap<String, Found>())
        private set
    var scanning by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun choose(uri: Uri?) {
        val old = tree
        if (uri != null && runCatching { resolver.takePersistableUriPermission(uri, READ) }.isFailure) {
            failed = true
            return
        }
        prefs.edit().putString(FOLDER, uri?.toString()).apply()
        tree = uri
        showFolder = true
        groups = emptyList()
        failed = false
        revision++
        if (old != null && old != uri) runCatching { resolver.releasePersistableUriPermission(old, READ) }
    }

    fun rescan() { revision++ }

    private var discovery: Discovery? = null

    suspend fun refresh(discovery: Discovery) {
        this.discovery = discovery
        val root = tree ?: return
        scanning = true
        failed = false
        try {
            val files = withContext(Dispatchers.IO) { runCatching { scan(root) }.getOrNull() }
            if (files == null) {
                failed = true
                groups = emptyList()
                return
            }
            val stored = json(MATCHES)
            matches = files.mapNotNull { g -> stored.optJSONObject(g.key)?.let { g.key to discovery.found(it) } }.toMap()
            groups = files
            val misses = json(MISSES)
            var asked = false
            for (g in files) {
                if (g.key in matches || revision == 0 && System.currentTimeMillis() - misses.optLong(g.key) < RETRY_MS) continue
                if (asked) delay(1_000)
                asked = true
                val hits = search(g.query) ?: break
                if (g.key in matches) continue
                if (hits.isEmpty()) {
                    misses.put(g.key, System.currentTimeMillis())
                    prefs.edit().putString(MISSES, misses.toString()).apply()
                } else match(g.key, hits.first())
            }
        } finally {
            scanning = false
        }
    }

    private fun json(key: String) = runCatching { JSONObject(prefs.getString(key, "{}").orEmpty()) }.getOrElse { JSONObject() }

    suspend fun search(text: String): List<Found>? = runCatching {
        AniListBrowse.page(AniListBrowse.Query(search = text, sort = listOf("SEARCH_MATCH")), 1, settings.anilistToken, prefs)
            .items.filter { it.kitsuId.isNotEmpty() }.map {
                Found("kitsu:${it.kitsuId}", if (it.format == "MOVIE") "movie" else "series", it.romaji, it.cover,
                    it.year.takeIf { y -> y > 0 }?.toString().orEmpty(), background = it.banner, nameJa = it.native)
            }
    }.getOrNull().also { currentCoroutineContext().ensureActive() }

    fun match(key: String, f: Found) {
        matches = matches + (key to f)
        val entry = JSONObject().put("id", f.id).put("type", f.type).put("name", f.name).put("poster", f.poster)
            .put("year", f.year).put("background", f.background).put("name_ja", f.nameJa)
        prefs.edit().putString(MATCHES, json(MATCHES).put(key, entry).toString()).apply()
    }

    fun saved(id: String) = prefs.edit().putStringSet(ADDED, prefs.getStringSet(ADDED, emptySet()).orEmpty() + id).apply()

    suspend fun fix(key: String, f: Found) {
        val old = matches[key]
        match(key, f)
        val added = prefs.getStringSet(ADDED, emptySet()).orEmpty()
        if (old == null || old.id !in added || matches.values.any { it.id == old.id }) return
        runCatching { discovery?.save(old, false) }
        prefs.edit().putStringSet(ADDED, added - old.id).apply()
    }

    fun query(id: String) = groups.firstNotNullOfOrNull { it.resolve(id, matches[it.key]) }

    fun following(id: String) = groups.firstNotNullOfOrNull { it.resolve(id, matches[it.key], delta = 1) }

    private suspend fun scan(root: Uri): List<Group> {
        val pending = ArrayDeque<Pair<String, String>>()
        val visited = mutableSetOf<String>()
        val videos = mutableListOf<Video>()
        val rootId = DocumentsContract.getTreeDocumentId(root)
        pending.add(rootId to rootId.substringAfterLast('/').substringAfterLast(':'))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (id, parent) = pending.removeFirst()
            if (!visited.add(id)) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(root, id)
            checkNotNull(resolver.query(children, columns, null, null, null)).use { rows ->
                while (rows.moveToNext()) {
                    val child = rows.getString(0) ?: continue
                    val name = rows.getString(1) ?: continue
                    if (rows.getString(2) == Document.MIME_TYPE_DIR) pending.add(child to name)
                    else videos.add(Video(DocumentsContract.buildDocumentUriUsingTree(root, child).toString(), name, parent))
                }
            }
        }
        return VideoNames.group(videos)
    }
}
