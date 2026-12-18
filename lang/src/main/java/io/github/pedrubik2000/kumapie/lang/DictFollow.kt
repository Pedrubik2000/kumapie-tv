package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

object DictFollow {
    const val REMOVED = "dict_removed_"
    const val FLAG = "follow"
    const val ORIGIN = "origin"
    const val LIST = "/share/list?own=1&$FLAG=1"
    const val LIST_WAIT_MS = 4_000
    private const val NOT_HERE = "dict_not_here"
    private const val HAD = "dict_had"
    private const val FROM = "dict_from"
    private const val SINCE = "dict_follow_since"

    class Store(val all: () -> List<YomitanDictionaries.Dict>, val delete: (String) -> Unit)

    fun store(dicts: YomitanDictionaries) = Store({ dicts.everything }, dicts::delete)

    fun removeEverywhere(dicts: YomitanDictionaries, folder: String) = removeEverywhere(store(dicts), dicts.prefs, folder)

    fun id(title: String): String = MessageDigest.getInstance("SHA-256").digest(title.toByteArray(Charsets.UTF_8)).take(16).joinToString("") { "%02x".format(it) }

    private fun generated(title: String) = title.startsWith(SeriesCharacterIds.TITLE)

    private fun plain(d: YomitanDictionaries.Dict) = d.owner.isEmpty() && !generated(d.title)

    fun marks(prefs: SharedPreferences): Map<String, Long> = prefs.all.mapNotNull { (k, v) ->
        if (k.startsWith(REMOVED)) (v as? String)?.toLongOrNull()?.let { k.removePrefix(REMOVED) to it } else null
    }.toMap()

    fun removed(prefs: SharedPreferences): Set<String> = marks(prefs).filterValues { it > 0 }.keys

    fun removeEverywhere(store: Store, prefs: SharedPreferences, folder: String, now: Long = System.currentTimeMillis()) {
        val d = store.all().firstOrNull { it.folder == folder } ?: return
        if (plain(d)) mark(prefs, d.title, now)
        store.delete(folder)
    }

    fun mark(prefs: SharedPreferences, title: String, now: Long = System.currentTimeMillis()) = prefs.edit().putString(REMOVED + id(title), now.toString()).apply()

    fun added(prefs: SharedPreferences, title: String, now: Long = System.currentTimeMillis()) {
        val id = id(title)
        val edit = prefs.edit()
        if ((marks(prefs)[id] ?: 0L) > 0) edit.putString(REMOVED + id, (-now).toString())
        ids(prefs, NOT_HERE).takeIf { id in it }?.let { edit.putString(NOT_HERE, JSONArray(it - id).toString()) }
        edit.apply()
    }

    private fun ids(prefs: SharedPreferences, key: String): Set<String> =
        runCatching { JSONArray(prefs.getString(key, null) ?: "[]") }.getOrDefault(JSONArray()).let { a -> (0 until a.length()).map(a::getString).toSet() }

    private fun from(prefs: SharedPreferences) = runCatching { JSONObject(prefs.getString(FROM, null) ?: "{}") }.getOrDefault(JSONObject())

    fun origin(prefs: SharedPreferences, me: String, folder: String): String = from(prefs).optJSONObject(folder)?.optString("o")?.ifEmpty { null } ?: me

    fun wanted(mine: List<YomitanDictionaries.Dict>, theirs: List<ShareClient.Dict>, me: String, removed: Set<String>, notHere: Set<String>): List<ShareClient.Dict> = theirs.filter { t ->
        val extra = t.extra ?: return@filter false
        val owner = extra.optString("owner")
        when {
            generated(t.title) && owner.isEmpty() -> false
            mine.any { it.folder == t.folder || it.title == t.title } -> false
            owner.isNotEmpty() -> extra.optString(ORIGIN) != me && mine.none { it.owner == owner && it.key == extra.optString("key") }
            else -> id(t.title).let { it !in removed && it !in notHere } && DictTake.missing(mine, listOf(t)).isNotEmpty()
        }
    }

    fun tidy(store: Store, prefs: SharedPreferences, now: Long = System.currentTimeMillis(), log: (String) -> Unit = {}): Set<String> {
        val since = prefs.getLong(SINCE, 0L).takeIf { it > 0 } ?: now.also { prefs.edit().putLong(SINCE, it).apply() }
        val marks = marks(prefs)
        store.all().filter { plain(it) && (marks[id(it.title)] ?: 0L) > since }.forEach { store.delete(it.folder); log("dictionaries: ${it.title} was removed on another device, removed here") }
        val have = store.all().filter(::plain).map { id(it.title) }.toSet()
        val had = ids(prefs, HAD)
        if (have.isEmpty() && had.isNotEmpty()) return ids(prefs, NOT_HERE)
        val notHere = ids(prefs, NOT_HERE) - have + (had - have - marks.keys)
        prefs.edit().putString(NOT_HERE, JSONArray(notHere).toString()).putString(HAD, JSONArray(have).toString()).apply()
        return notHere
    }

    fun pass(store: Store, prefs: SharedPreferences, me: String, source: String, list: () -> ShareClient.Listing,
             take: (ShareClient.Dict, List<ShareClient.Dict>) -> Unit, log: (String) -> Unit = {}, stop: () -> Boolean = { false }): Int {
        val notHere = tidy(store, prefs, log = log)
        val listing = list()
        if (!listing.follow) return 0
        val theirs = listing.dicts
        val from = from(prefs)
        for (folder in from.keys().asSequence().toList()) {
            val d = store.all().firstOrNull { it.folder == folder }
            if (d == null) from.remove(folder)
            else if (from.getJSONObject(folder).optString("s") == source && theirs.isNotEmpty() && theirs.none { it.extra?.optString("owner") == d.owner && it.extra.optString("key") == d.key }) {
                store.delete(folder); from.remove(folder); log("dictionaries: ${d.title} left $source, removed here")
            }
        }
        prefs.edit().putString(FROM, from.toString()).apply()
        var taken = 0
        for (d in wanted(store.all(), theirs, me, removed(prefs), notHere)) {
            if (stop()) break
            take(d, theirs)
            if (d.extra?.optString("owner").orEmpty().isNotEmpty())
                prefs.edit().putString(FROM, from(prefs).put(d.folder, JSONObject().put("s", source).put("o", d.extra?.optString(ORIGIN)?.ifEmpty { null } ?: source)).toString()).apply()
            taken++
            log("dictionaries: took ${d.title} from $source (${d.size / 1_000_000} MB)")
        }
        tidy(store, prefs)
        return taken
    }

    fun pass(dicts: YomitanDictionaries, prefs: SharedPreferences, address: String, me: String, secret: String, source: String, log: (String) -> Unit = {}, stop: () -> Boolean = { false }): Int =
        pass(store(dicts), prefs, me, source, { ShareClient.list(address, me, secret, LIST, LIST_WAIT_MS) }, { d, theirs -> DictTake.take(dicts, address, me, secret, d, theirs) { _, _ -> } }, log, stop)
}
