package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject

object HdSync {
    const val SORT = "hd.p.ja.sortFrequencyDictionary"
    private const val SHARED = "shared."
    private const val HD = "hd."
    private const val FRESH_MS = 30_000L

    @Volatile var store: ((JSONObject) -> JSONObject)? = null
        set(value) { field = value; sort = null }
    @Volatile var changed: () -> Unit = {}
    @Volatile var log: (String) -> Unit = {}
    @Volatile private var sort: Pair<Long, String?>? = null

    fun outgoing(out: JSONObject) {
        val file = file(JSONObject()) ?: return
        for (n in file.keys()) if (n.startsWith(HD)) file.optJSONObject(n)?.let { out.put(SHARED + n, it) }
    }

    fun incoming(theirs: JSONObject?) {
        if (store == null || theirs == null) return
        val hd = JSONObject()
        for (n in theirs.keys()) if (n.startsWith(SHARED + HD)) theirs.optJSONObject(n)?.let { hd.put(n.removePrefix(SHARED), it) }
        if (hd.length() == 0) return
        file(hd) ?: return
        sort = null
        runCatching { changed() }
    }

    fun sortDictionary(now: Long = System.currentTimeMillis()): String? {
        sort?.takeIf { now - it.first < FRESH_MS }?.let { return it.second }
        val v = file(JSONObject())?.optJSONObject(SORT)?.opt("v")?.takeIf { it != JSONObject.NULL }?.toString()?.ifBlank { null }
        sort = now to v
        return v
    }

    private fun file(theirs: JSONObject): JSONObject? = store?.let { f -> runCatching { f(theirs) }.onFailure { log("hachidori settings: $it") }.getOrNull() }
}
