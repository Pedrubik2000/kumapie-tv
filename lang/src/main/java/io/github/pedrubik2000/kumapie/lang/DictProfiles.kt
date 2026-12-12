package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

object DictProfiles {
    const val KEY = "dict_profiles"
    const val ACTIVE = "dict_profile_active"
    const val ACTIVE_AT = "dict_profile_active_at"
    const val MAIN = "main"

    data class Profile(val id: String, val name: String, val order: String)

    val LOCK = Any()
    val version = MutableStateFlow(0)

    fun write(prefs: SharedPreferences, change: (String?) -> String?) = synchronized(LOCK) {
        prefs.edit().putString(KEY, change(prefs.getString(KEY, null))).apply()
        version.value++
    }

    private fun entries(text: String?): List<JSONObject> =
        runCatching { JSONArray(text) }.getOrNull()?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    private val JSONObject.id get() = optString("id")
    private val JSONObject.gone get() = optBoolean("gone")

    private fun entry(id: String, name: String, order: String?) =
        JSONObject().put("id", id).put("name", name).put("order", runCatching { JSONArray(order) }.getOrDefault(JSONArray()))

    private fun tomb(id: String) = JSONObject().put("id", id).put("gone", true)

    fun live(text: String?): List<Profile> = entries(text).filter { !it.gone && it.id.isNotBlank() }.distinctBy { it.id }
        .map { Profile(it.id, it.optString("name"), it.optJSONArray("order")?.toString() ?: "[]") }.sortedBy { it.id != MAIN }

    fun order(text: String?, id: String): String? = live(text).firstOrNull { it.id == id }?.order

    fun active(text: String?, wanted: String?): String = wanted?.takeIf { w -> live(text).any { it.id == w } } ?: MAIN

    fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(12)

    fun outgoing(recorded: String?, mainOrder: String?, list: List<YomitanDictionaries.Dict>, active: String): String {
        val old = entries(recorded)
        val seeded = if (old.any { it.id == MAIN && !it.gone }) old else listOf(entry(MAIN, "Main", mainOrder)) + old
        val out = seeded.map { e ->
            if (e.gone) e else {
                val was = e.optJSONArray("order")?.toString()
                val now = DictOrder.outgoing(was, if (e.id == active) list else DictOrder.apply(list, was))
                if (now == was) e else JSONObject(e.toString()).put("order", JSONArray(now))
            }
        }
        return if (recorded != null && seeded === old && out.indices.all { out[it] === old[it] }) recorded else JSONArray(out).toString()
    }

    private fun put(text: String?, entry: JSONObject): String {
        val e = entries(text).toMutableList()
        val i = e.indexOfFirst { it.id == entry.id }
        if (i >= 0) e[i] = entry else if (entry.id == MAIN) e.add(0, entry) else e += entry
        return JSONArray(e).toString()
    }

    fun create(text: String?, id: String, name: String, order: String) = put(text, entry(id, name, order))

    fun rename(text: String?, id: String, name: String): String? =
        entries(text).firstOrNull { it.id == id && !it.gone }?.let { put(text, JSONObject(it.toString()).put("name", name)) } ?: text

    fun delete(text: String?, id: String): String? = if (id == MAIN) text else put(text, tomb(id))

    fun takeMain(text: String?, order: String): String? {
        val main = entries(text).firstOrNull { it.id == MAIN && !it.gone }
        if (main != null && same(main.optJSONArray("order")?.toString(), order)) return text
        return put(text, (main?.let { JSONObject(it.toString()) } ?: entry(MAIN, "Main", null)).put("order", runCatching { JSONArray(order) }.getOrDefault(JSONArray())))
    }

    private fun same(a: String?, b: String?): Boolean {
        fun keys(s: String?) = entries(s).map { Triple(DictOrder.base(it.optString("t")), it.optString("l"), it.optBoolean("on", true)) }
        return keys(a) == keys(b)
    }

    fun merge(mine: String?, theirs: String): String {
        val they = entries(theirs)
        val whole = runCatching { JSONArray(theirs).length() }.getOrNull()
        if (whole == null || whole != they.size || they.any { it.id.isBlank() }) return mine ?: "[]"
        val m = entries(mine)
        val gone = (they + m).filter { it.gone }.map { it.id }.toSet()
        val ids = they.map { it.id }.toSet()
        val out = they.map { if (it.id in gone && !it.gone) tomb(it.id) else it } +
            m.filter { it.id !in ids }.map { if (it.id in gone && !it.gone) tomb(it.id) else it }
        return if (out.size == they.size && out.indices.all { out[it] === they[it] }) theirs else JSONArray(out).toString()
    }
}

private val YomitanDictionaries.profilesText get() = prefs.getString(DictProfiles.KEY, null)

private fun YomitanDictionaries.putProfiles(change: (String?) -> String?) = DictProfiles.write(prefs, change)

fun YomitanDictionaries.profiles() = DictProfiles.live(profilesText)

fun YomitanDictionaries.activeProfile() = DictProfiles.active(profilesText, prefs.getString(DictProfiles.ACTIVE, null))

internal fun YomitanDictionaries.saveOrders(list: List<YomitanDictionaries.Dict>) = synchronized(DictProfiles.LOCK) {
    val active = activeProfile()
    val profiles = DictProfiles.outgoing(profilesText, prefs.getString(DictOrder.KEY, null), list, active)
    val main = if (active == DictProfiles.MAIN) list else DictOrder.apply(list, DictProfiles.order(profiles, DictProfiles.MAIN))
    prefs.edit().putString(DictProfiles.KEY, profiles).putString(DictOrder.KEY, DictOrder.outgoing(prefs.getString(DictOrder.KEY, null), main)).apply()
    DictProfiles.version.value++
}

fun YomitanDictionaries.useProfile(id: String) = synchronized(this) {
    val now = System.currentTimeMillis()
    applyProfile(id, now)
    HdSync.useProfile(activeProfile(), now)
}

private fun YomitanDictionaries.applyProfile(id: String, at: Long) {
    prefs.edit().putString(DictProfiles.ACTIVE, id).putLong(DictProfiles.ACTIVE_AT, at).apply()
    reorder(DictProfiles.order(profilesText, activeProfile()))
}

fun YomitanDictionaries.followHachidori() = synchronized(this) {
    val (hd, at) = HdSync.activeProfileAt() ?: return@synchronized HdSync.useProfile(activeProfile(), prefs.getLong(DictProfiles.ACTIVE_AT, 0L).coerceAtLeast(1L))
    if (hd != activeProfile() && at > prefs.getLong(DictProfiles.ACTIVE_AT, 0L) && profiles().any { it.id == hd }) applyProfile(hd, at)
}

fun YomitanDictionaries.newProfile(name: String) = synchronized(this) {
    val id = DictProfiles.newId()
    putProfiles { DictProfiles.create(it, id, name, DictOrder.of(all.value)) }
    useProfile(id)
}

fun YomitanDictionaries.renameProfile(id: String, name: String) = synchronized(this) { putProfiles { DictProfiles.rename(it, id, name) } }

fun YomitanDictionaries.deleteProfile(id: String) = synchronized(this) {
    putProfiles { DictProfiles.delete(it, id) }
    useProfile(activeProfile())
}

fun YomitanDictionaries.takeSynced(changed: Set<String>): Unit = synchronized(this) {
    if (DictOrder.KEY !in changed && DictProfiles.KEY !in changed) return
    val order = prefs.getString(DictOrder.KEY, null)
    putProfiles { text ->
        val fromOrder = (DictOrder.KEY in changed && DictProfiles.KEY !in changed) || DictProfiles.order(text, DictProfiles.MAIN) == null
        if (order != null && fromOrder) DictProfiles.takeMain(text, order) else text
    }
    reorder(DictProfiles.order(profilesText, activeProfile()) ?: order)
}
