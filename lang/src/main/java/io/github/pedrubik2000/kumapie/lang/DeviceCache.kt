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
    class Snap(val dump: JSONObject, val events: List<JSONObject>, val cards: List<CardKey>)
    class Text(val stamp: Stamp, val text: String, known: JSONArray? = null) { val array: JSONArray by lazy { known ?: JSONArray(text) } }

    private val snaps = HashMap<String, Pair<Stamp, Snap>>()
    private val texts = HashMap<String, Text>()
    private var union: Triple<JSONArray, List<Snap>, JSONArray>? = null
    private val known = HashMap<String, Triple<Set<String>, Long, JSONObject>>()

    @Synchronized fun clear() { snaps.clear(); texts.clear(); union = null; known.clear() }

    @Synchronized fun snap(db: File, build: () -> Snap?): Snap? {
        val s = Stamp(listOf(db, File(db.path + "-wal"), File(db.path + "-journal")))
        snaps[db.path]?.takeIf { it.first.same(s) }?.let { return it.second }
        return build()?.also { if (s.settled()) snaps[db.path] = s to it else snaps.remove(db.path) }
    }

    @Synchronized fun text(f: File): Text? {
        if (!f.exists()) { texts.remove(f.path); return null }
        val s = Stamp(listOf(f))
        texts[f.path]?.takeIf { it.stamp.same(s) }?.let { return it }
        return Text(s, f.readText()).also { if (s.settled()) texts[f.path] = it else texts.remove(f.path) }
    }

    /** Writes [text] to [f] (through a .part file) unless it already holds exactly that; true = written. */
    @Synchronized fun write(f: File, text: String, array: JSONArray? = null): Boolean {
        if (text(f)?.text == text) return false
        File(f.path + ".part").apply { writeText(text) }.let { java.nio.file.Files.move(it.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        texts[f.path] = Text(Stamp(listOf(f)), text, array)
        return true
    }

    /** This device's carded entry: the stored one (same `made`) while its keys and forms are what they were, else a new one stamped [now]. */
    fun ownCarded(stored: JSONObject?, device: String, now: Long, keys: Collection<String>, forms: Map<String, Collection<String>>): JSONObject {
        val same = WordSync.own(device, stored?.optLong("made") ?: now, keys, forms).getJSONObject(device)
        return if (stored != null && stored.toString() == same.toString()) stored else WordSync.own(device, now, keys, forms).getJSONObject(device)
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
