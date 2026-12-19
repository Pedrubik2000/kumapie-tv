package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject

object HdSync {
    const val SORT = "hd.p.ja.sortFrequencyDictionary"
    const val ACTIVE = "local.activeProfile"
    private const val HD_MAIN = "ja"
    private const val SHARED = "shared."
    private const val HD = "hd."
    private const val FRESH_MS = 30_000L
    val PER_DEVICE = Regex("""hd\.p\.[^.]+\.(popupWidthPx|popupHeightPx)""")

    @Volatile var store: ((JSONObject) -> JSONObject)? = null
        set(value) { field = value; sort = null }
    @Volatile var local: ((JSONObject) -> JSONObject)? = null
    @Volatile var changed: () -> Unit = {}
    @Volatile var log: (String) -> Unit = {}
    @Volatile private var sort: Pair<Long, String?>? = null
    private val taking = ThreadLocal<Boolean>()

    val receiving: Boolean get() = taking.get() == true

    fun outgoing(out: JSONObject) {
        val file = file(JSONObject()) ?: return
        for (n in file.keys()) if (n.startsWith(HD) && !PER_DEVICE.matches(n)) file.optJSONObject(n)?.let { out.put(SHARED + n, it) }
    }

    fun incoming(theirs: JSONObject?) {
        if (store == null || theirs == null) return
        val hd = JSONObject()
        for (n in theirs.keys()) if (n.startsWith(SHARED + HD) && !PER_DEVICE.matches(n.removePrefix(SHARED))) theirs.optJSONObject(n)?.let { hd.put(n.removePrefix(SHARED), it) }
        if (hd.length() == 0) return
        val before = file(JSONObject()) ?: return
        taking.set(true)
        val after = try { file(hd) } finally { taking.remove() } ?: return
        if (hd.keys().asSequence().none { after.opt(it)?.toString() != before.opt(it)?.toString() }) return
        sort = null
        runCatching { changed() }
    }

    fun sortSetting(now: Long = System.currentTimeMillis()): Result<String?> {
        sort?.takeIf { now - it.first < FRESH_MS }?.let { return Result.success(it.second) }
        val f = store ?: return Result.success(null)
        return runCatching { f(JSONObject()) }.onFailure { log("hachidori settings: $it") }
            .map { it.optJSONObject(SORT)?.opt("v")?.takeIf { v -> v != JSONObject.NULL }?.toString()?.ifBlank { null } }
            .onSuccess { sort = now to it }
    }

    fun sortDictionary(now: Long = System.currentTimeMillis()): String? = sortSetting(now).getOrNull()

    fun activeProfile(): String? = activeProfileAt()?.first

    fun activeProfileAt(): Pair<String, Long>? = own(JSONObject())?.optJSONObject(ACTIVE)?.let { o ->
        o.opt("v")?.takeIf { it != JSONObject.NULL }?.toString()?.ifBlank { null }?.let { (if (it == HD_MAIN) DictProfiles.MAIN else it) to o.optLong("t") }
    }

    fun useProfile(id: String, now: Long = System.currentTimeMillis()) {
        val v = if (id == DictProfiles.MAIN) HD_MAIN else id
        own(JSONObject().put(ACTIVE, JSONObject().put("v", v).put("t", now).put("by", "kumapie"))) ?: return
        runCatching { changed() }
    }

    fun popupOption(name: String): Any? = activeKey(name)?.let { own(JSONObject())?.optJSONObject(it)?.opt("v") }

    fun setPopupOption(name: String, value: Any, now: Long = System.currentTimeMillis()) {
        val key = activeKey(name) ?: return
        val old = own(JSONObject())?.optJSONObject(key)
        if (old?.opt("v")?.toString() == value.toString()) return
        own(JSONObject().put(key, JSONObject().put("v", value).put("t", maxOf(now, (old?.optLong("t") ?: 0L) + 1)).put("by", "kumapie"))) ?: return
        runCatching { changed() }
    }

    private fun activeKey(name: String): String? {
        if (local == null && store == null) return null
        val id = activeProfile() ?: DictProfiles.MAIN
        return "hd.p.${if (id == DictProfiles.MAIN) HD_MAIN else id}.$name"
    }

    private fun own(theirs: JSONObject): JSONObject? = (local ?: store)?.let { f -> runCatching { f(theirs) }.onFailure { log("hachidori settings: $it") }.getOrNull() }

    private fun file(theirs: JSONObject): JSONObject? = store?.let { f -> runCatching { f(theirs) }.onFailure { log("hachidori settings: $it") }.getOrNull() }
}
