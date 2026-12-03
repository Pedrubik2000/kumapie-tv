package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What a hub sync rebuilds again and again, kept in memory only (an app restart starts empty): each SRS store's dump / events / card keys,
 * events.json and the like, and the known-words JSON. A cached value is valid while its files' lastModified + length are the same, and is
 * only kept when those files were last written more than [RACY] ms before it was read (a write in the same millisecond could hide).
 */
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

    /**
     * The carded map (own keys + the stored peers'), the same object again while every input in [key] is the very same object (strings: equal).
     * A rebuild keeps [device]'s previous entry (its `made`) when only `made` differs, so carded.json isn't rewritten on every sync.
     */
    @Synchronized fun carded(key: List<Any?>, device: String, build: () -> JSONObject): JSONObject {
        carded?.takeIf { (k, _) -> k.size == key.size && k.indices.all { i -> k[i] === key[i] || (k[i] is String && k[i] == key[i]) } }?.let { return it.second }
        val old = carded?.second?.optJSONObject(device)
        return build().also { o -> if (old != null && bare(old) == bare(o.optJSONObject(device))) o.put(device, old); carded = key to o }
    }

    private fun bare(o: JSONObject?) = o?.let { JSONObject(it.toString()).apply { remove("made") }.toString() }

    /** [f] parsed once per content ([text]'s cached [Text] object); null when the file doesn't exist. */
    @Suppress("UNCHECKED_CAST")
    @Synchronized fun <T : Any> parsed(f: File, parse: (String) -> T): T? = text(f)?.let { t ->
        (parsed[f.path]?.takeIf { it.first === t }?.second as T?) ?: parse(t.text).also { parsed[f.path] = t to it }
    }

    private val seen = java.util.WeakHashMap<Any, Any>()

    /** True (and remembered) when [value] is not the very object last seen for [key]: work that only depends on [value] can be skipped. */
    @Synchronized fun changed(key: Any, value: Any): Boolean = (seen[key] !== value).also { if (it) seen[key] = value }

    /** A new map with [stored]'s entries (the very same objects, [stored] itself is never changed) and [device] -> [own]. */
    fun withOwn(stored: JSONObject?, device: String, own: JSONObject): JSONObject =
        JSONObject().apply { stored?.keys()?.forEach { put(it, stored.get(it)) } }.put(device, own)

    private fun stamp(db: File) = Stamp(listOf(db, File(db.path + "-wal"), File(db.path + "-journal")))

    /**
     * A store just took peer events ([Srs.take]): its revlog grew and its cards were replayed, but no card or key came or went and every
     * new event is already in events.json. So [old]'s events and card keys stay right for the unions and the carded map, and its dump is
     * read again only if asked for. Kept only while the files are unsettled: then a real rebuild, which also catches a rating of this
     * device's written in that window. Saves the full dumps (~1.4 s on the Tab S7+) on every /sync that brings ratings.
     * Only after [current] said yes just before the take: a rating or card of this device's since [old] was built means a real rebuild.
     */
    @Synchronized fun carry(db: File, old: Snap, dump: () -> JSONObject) { carried[db.path] = stamp(db) to Snap(dump, old.events, old.cards) }

    /** True when [snap] is what [db]'s files hold right now (the kept entry, its files unchanged since). */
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

    /** Writes [text] to [f] (through a .part file) unless it already holds exactly that; true = written. [value] = [text] already parsed, for [parsed]. */
    @Synchronized fun write(f: File, text: String, array: JSONArray? = null, value: Any? = null): Boolean {
        if (text(f)?.text == text) return false
        File(f.path + ".part").apply { writeText(text) }.let { java.nio.file.Files.move(it.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        texts[f.path] = Text(Stamp(listOf(f)), text, array).also { t -> if (value != null) parsed[f.path] = t to value else parsed.remove(f.path) }
        return true
    }

    /** [DeviceFile.union] of the stored events and the stores' own, the same array again while both inputs are the very same objects. */
    @Synchronized fun union(stored: JSONArray, own: List<Snap>): JSONArray {
        union?.takeIf { it.first === stored && it.second.size == own.size && it.second.indices.all { i -> it.second[i] === own[i] } }?.let { return it.third }
        return DeviceFile.union(stored, own.flatMap { it.events }).also { union = Triple(stored, own, it) }
    }

    /** A language's known-words JSON, rebuilt only when its word set (a new set each time the lists change) or time changed. */
    @Synchronized fun known(code: String, words: Set<String>, time: Long, build: () -> JSONObject): JSONObject {
        known[code]?.takeIf { it.first === words && it.second == time }?.let { return it.third }
        return build().also { known[code] = Triple(words, time, it) }
    }
}

/** One line of "name ms" per timed step, for the `hub timing detail:` log. */
internal class Steps {
    private val out = ArrayList<String>()
    fun <T> time(name: String, block: () -> T): T {
        val t = System.nanoTime()
        try { return block() } finally { out += "$name ${(System.nanoTime() - t) / 1_000_000}" }
    }
    fun take(): String = out.joinToString(", ").also { out.clear() }
}
