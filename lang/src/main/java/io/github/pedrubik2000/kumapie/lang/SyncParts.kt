package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kumahub.srs.SyncProtocol
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SyncParts(
    private val prefs: SharedPreferences,
    private val progress: Progress,
    private val settingsState: File,
    private val device: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val personal: PersonalDictionary? = null,
) {
    class Part(val name: String, val out: (own: Boolean) -> Any?, val take: (JSONObject?) -> Set<String>)

    val settings = Part(SettingsSync.PART, { SettingsSync.outgoing(prefs, settingsState, device(), now()) }) { SettingsSync.incoming(prefs, settingsState, it) }

    val streams = Part("streams", { StreamsMerge.json(StreamsMerge.mine(prefs)) }) { theirs ->
        theirs?.let { StreamsMerge.write(prefs, StreamsMerge.streams(StreamsMerge.mine(prefs), it)) }
        emptySet()
    }

    val progressPart = Part("progress", { own ->
        val parts = progress.parts()
        if (!own) parts else parts.optJSONObject(progress.device)?.let { JSONObject().put(progress.device, it) }
    }) { theirs ->
        theirs?.takeIf { it.length() > 0 }?.let { progress.useOthers(others(progress.parts(), progress.device, it)) }
        emptySet()
    }

    val all = listOf(settings, streams, progressPart)

    fun putAll(req: JSONObject, own: Boolean = false): JSONObject = req.apply {
        all.forEach { put(it.name, it.out(own)) }
        personal?.let { put("personal", it.entries()) }
    }

    fun takeAll(answer: JSONObject): Set<String> {
        personal?.let { p -> answer.optJSONArray("personal")?.let { p.absorb(it) } }
        return all.flatMap { it.take(answer.optJSONObject(it.name)) }.toSet()
    }

    companion object {
        fun others(mine: JSONObject, device: String, theirs: JSONObject): JSONObject {
            val out = JSONObject().apply { for (k in mine.keys()) if (k != device) put(k, mine.get(k)) }
            for (k in theirs.keys()) {
                val t = theirs.getJSONObject(k)
                if (k != device && out.optJSONObject(k)?.let { newer(t, it) } != false) out.put(k, t)
            }
            return out
        }

        private fun newer(a: JSONObject, b: JSONObject) = age(a).let { x -> age(b).let { y -> x.first > y.first || (x.first == y.first && x.second > y.second) } }

        private fun age(p: JSONObject): Pair<Long, Double> {
            var t = 0L
            fun each(name: String, time: (Any) -> Long) { p.optJSONObject(name)?.let { o -> for (k in o.keys()) t = maxOf(t, runCatching { SyncProtocol.toMs(time(o.get(k))) }.getOrDefault(0)) } }
            each("pos") { (it as JSONArray).optLong(1) }
            each("marked") { (it as JSONArray).optLong(1) }
            each("ranges") { (it as JSONArray).optLong(0) }
            each("done") { (it as Number).toLong() }
            each("unwatched") { (it as Number).toLong() }
            each("read") { (it as JSONObject).optLong("at") }
            each("books") { (it as JSONObject).optLong("at") }
            val watch = p.optJSONObject("watch")?.let { o -> o.keys().asSequence().sumOf { o.optDouble(it, 0.0) } } ?: 0.0
            return t to watch
        }
    }
}
