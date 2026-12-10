package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.objects
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal object DeviceCache {
    const val RACY = 1500L

    class Stamp(files: List<File>) {
        val v = files.flatMap { listOf(it.lastModified(), it.length()) }
        fun settled(now: Long = System.currentTimeMillis()) = v.indices.step(2).all { now - v[it] > RACY }
        fun same(o: Stamp) = v == o.v
    }

    class CardKey(val id: Long, val note: Long, val key: String?)
    class Snap(dumpOf: () -> JSONObject, val events: List<JSONObject>, val cards: List<CardKey>) {
        constructor(dump: JSONObject, events: List<JSONObject>, cards: List<CardKey>) : this({ dump }, events, cards)
        val dump: JSONObject by lazy(dumpOf)
    }
    class Text(val stamp: Stamp, val text: String, known: JSONArray? = null) { val array: JSONArray by lazy { known ?: JSONArray(text) } }

    private val snaps = HashMap<String, Pair<Stamp, Snap>>()
    private val texts = HashMap<String, Text>()
    private var union: Triple<JSONArray, List<Snap>, JSONArray>? = null
    private val known = HashMap<String, Triple<Set<String>, Long, JSONObject>>()

    private var carded: Pair<List<Any?>, JSONObject>? = null
    private val parsed = HashMap<String, Pair<Text, Any>>()

    private val carried = HashMap<String, Pair<Stamp, Snap>>()

    @Synchronized fun clear() { snaps.clear(); carried.clear(); texts.clear(); union = null; known.clear(); carded = null; parsed.clear(); seen.clear() }

    @Synchronized fun carded(key: List<Any?>, device: String, build: () -> JSONObject): JSONObject {
        carded?.takeIf { (k, _) -> k.size == key.size && k.indices.all { i -> k[i] === key[i] || (k[i] is String && k[i] == key[i]) } }?.let { return it.second }
        val old = carded?.second?.optJSONObject(device)
        return build().also { o -> if (old != null && bare(old) == bare(o.optJSONObject(device))) o.put(device, old); carded = key to o }
    }

    private fun bare(o: JSONObject?) = o?.let { JSONObject(it.toString()).apply { remove("made") }.toString() }

    @Suppress("UNCHECKED_CAST")
    @Synchronized fun <T : Any> parsed(f: File, parse: (String) -> T): T? = text(f)?.let { t ->
        (parsed[f.path]?.takeIf { it.first === t }?.second as T?) ?: parse(t.text).also { parsed[f.path] = t to it }
    }

    private val seen = java.util.WeakHashMap<Any, Any>()

    @Synchronized fun changed(key: Any, value: Any): Boolean = (seen[key] !== value).also { if (it) seen[key] = value }

    fun withOwn(stored: JSONObject?, device: String, own: JSONObject): JSONObject =
        JSONObject().apply { stored?.keys()?.forEach { put(it, stored.get(it)) } }.put(device, own)

    private fun stamp(db: File) = Stamp(listOf(db, File(db.path + "-wal"), File(db.path + "-journal")))

    @Synchronized fun carry(db: File, old: Snap, dump: () -> JSONObject) { carried[db.path] = stamp(db) to Snap(dump, old.events, old.cards) }

    @Synchronized fun current(db: File, snap: Snap): Boolean =
        stamp(db).let { s -> listOfNotNull(snaps[db.path], carried[db.path]).any { it.second === snap && it.first.same(s) } }

    @Synchronized fun snap(db: File, now: Long = System.currentTimeMillis(), build: () -> Snap?): Snap? {
        val s = stamp(db)
        snaps[db.path]?.takeIf { it.first.same(s) }?.let { return it.second }
        carried[db.path]?.takeIf { it.first.same(s) && !s.settled(now) }?.let { return it.second }
        return build()?.also { if (s.settled(now)) snaps[db.path] = s to it else snaps.remove(db.path) }
    }

    @Synchronized fun text(f: File): Text? {
        if (!f.exists()) { texts.remove(f.path); return null }
        val s = Stamp(listOf(f))
        texts[f.path]?.takeIf { it.stamp.same(s) }?.let { return it }
        return Text(s, f.readText()).also { if (s.settled()) texts[f.path] = it else texts.remove(f.path) }
    }

    @Synchronized fun write(f: File, text: String, array: JSONArray? = null, value: Any? = null): Boolean {
        if (text(f)?.text == text) return false
        File(f.path + ".part").apply { writeText(text) }.let { java.nio.file.Files.move(it.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        texts[f.path] = Text(Stamp(listOf(f)), text, array).also { t -> if (value != null) parsed[f.path] = t to value else parsed.remove(f.path) }
        return true
    }

    fun unionById(a: JSONArray, b: List<JSONObject>): JSONArray = a.objects().mapTo(HashSet()) { it.getLong("id") }.let { ids ->
        if (b.all { it.getLong("id") in ids }) a else JSONArray((a.objects() + b).associateBy { it.getLong("id") }.toSortedMap().values.toList()) }

    @Synchronized fun union(stored: JSONArray, own: List<Snap>): JSONArray {
        union?.takeIf { it.first === stored && it.second.size == own.size && it.second.indices.all { i -> it.second[i] === own[i] } }?.let { return it.third }
        return unionById(stored, own.flatMap { it.events }).also { union = Triple(stored, own, it) }
    }

    @Synchronized fun known(code: String, words: Set<String>, time: Long, build: () -> JSONObject): JSONObject {
        known[code]?.takeIf { it.first === words && it.second == time }?.let { return it.third }
        return build().also { known[code] = Triple(words, time, it) }
    }
}

internal class Steps {
    private val out = ArrayList<String>()
    fun <T> time(name: String, block: () -> T): T {
        val t = System.nanoTime()
        try { return block() } finally { out += "$name ${(System.nanoTime() - t) / 1_000_000}" }
    }
    fun take(): String = out.joinToString(", ").also { out.clear() }
}
