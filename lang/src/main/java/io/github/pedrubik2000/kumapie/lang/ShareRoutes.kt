package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubServer.Reply
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ShareRoutes {
    private val none = ByteArray(0)

    fun add(server: HubServer, context: Context, label: String, local: () -> List<Pair<SavedEpisodes.Meta, File>> = { emptyList() }, saved: SavedEpisodes = SavedEpisodes.of(context),
            origin: ((String) -> String)? = null) {
        val y = YomitanDictionaries.get(context)
        add(server, saved, y.base, File(context.cacheDir, "share"), { f -> y.everything.firstOrNull { it.folder == f }?.let { d -> DictJson.toJson(d).apply { if (origin != null && d.owner.isNotEmpty()) put(DictFollow.ORIGIN, origin(f)) } } },
            label, audio = FastAudio.dir(context), local = local, owned = { if (origin == null) emptyList() else y.everything.filter { it.owner.isNotEmpty() }.map { it.folder to it.title } }, follow = origin != null) { y.all.value.map { it.folder to it.title } }
    }

    fun add(server: HubServer, store: SavedEpisodes, dictBase: File, cache: File, meta: (String) -> JSONObject? = { null }, label: String = "",
            relay: ShareRelay = ShareRelay(server.store), audio: File? = null, local: () -> List<Pair<SavedEpisodes.Meta, File>> = { emptyList() },
            owned: () -> List<Pair<String, String>> = { emptyList() }, follow: Boolean = false, dicts: () -> List<Pair<String, String>>) {
        server.route(ShareRelay.LIST) { call ->
            val mine = local()
            val o = list(store, dictBase, if (DictFollow.FLAG in call.query) dicts() + owned() else dicts(), meta, mine.map { it.first }).put("label", label)
            if (follow) o.put(DictFollow.FLAG, true)
            audio?.let(FastAudio::manifest)?.let { o.put("audio", JSONObject().put("version", it.getString("bundleVersion")).put("size", FastAudio.size(audio))) }
            if (ShareRelay.OWN !in call.query) {
                val here = store.list().map { it.id }.toSet() + mine.map { it.first.id }
                relay.others(call.device).filter { it.id !in here }.distinctBy { it.id }.forEach { o.getJSONArray("episodes").put(it.json()) }
            }
            Reply(200, o.toString().toByteArray())
        }
        server.route("/share/file") { call ->
            val id = call.query["id"].orEmpty()
            val from = call.query["from"].orEmpty()
            when {
                from.isEmpty() -> (store.file(id) ?: local().firstOrNull { it.first.id == id }?.second?.takeIf { it.isFile })?.let { Reply(200, none, file = it) } ?: Reply(404, none)
                from != call.device && relay.has(from) -> Reply(200, none, open = { relay.open(from, id, it) })
                else -> Reply(404, none)
            }
        }
        server.route(FastAudio.ROUTE) { call ->
            val name = call.query["file"].orEmpty()
            val current = audio?.let(FastAudio::manifest)?.optString("bundleVersion")
            when {
                audio == null || current == null -> Reply(404, none)
                name != FastAudio.MANIFEST && call.query["v"] != current -> Reply(409, none)
                else -> FastAudio.file(audio, name)?.let { Reply(200, none, file = it) } ?: Reply(404, none)
            }
        }
        server.route(AudioSources.ROUTE) { call -> AudioSources.hub(audio, call.query).let { (code, body) -> Reply(code, body) } }
        server.route("/share/dict") { call ->
            folder(dictBase, call.query["folder"].orEmpty(), dicts() + owned())?.let { Reply(200, none, file = zip(it, cache)) } ?: Reply(404, none)
        }
    }

    fun list(store: SavedEpisodes, dictBase: File, dicts: List<Pair<String, String>>, meta: (String) -> JSONObject? = { null }, local: List<SavedEpisodes.Meta> = emptyList()): JSONObject = JSONObject()
        .put("episodes", JSONArray((store.list() + local.filter { l -> store.get(l.id) == null }).map { it.json() }))
        .put("dicts", JSONArray(dicts.mapNotNull { (f, t) -> folder(dictBase, f, dicts)?.let { JSONObject().put("folder", f).put("title", t).put("size", it.walk().filter(File::isFile).sumOf(File::length)).put("extra", meta(f)) } }))

    fun folder(base: File, name: String, dicts: List<Pair<String, String>>): File? {
        if (name.isEmpty() || name == "." || name == ".." || '/' in name || '\\' in name || dicts.none { it.first == name }) return null
        return File(base, name).takeIf { it.isDirectory && it.canonicalFile.parentFile == base.canonicalFile }
    }

    @Synchronized fun zip(dir: File, cache: File): File {
        val out = File(cache.apply { mkdirs() }, "${dir.name}.zip")
        if (out.isFile && out.lastModified() >= dir.walk().maxOf { it.lastModified() }) return out
        val tmp = File(cache, "${dir.name}-${System.nanoTime()}.zip.part")
        ZipOutputStream(tmp.outputStream().buffered()).use { z ->
            z.setLevel(java.util.zip.Deflater.BEST_SPEED)
            dir.walk().filter { it.isFile }.forEach { f ->
                z.putNextEntry(ZipEntry(f.relativeTo(dir).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
        out.delete()
        if (tmp.renameTo(out)) return out
        cache.listFiles { f -> f.name.startsWith("${dir.name}-") && f.name.endsWith(".zip") }?.forEach { it.delete() }
        return File(cache, "${dir.name}-${System.nanoTime()}.zip").takeIf { tmp.renameTo(it) } ?: tmp
    }
}
