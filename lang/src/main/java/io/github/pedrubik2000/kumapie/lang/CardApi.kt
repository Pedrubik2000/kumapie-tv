package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.CardDelete
import kumahub.srs.CardWire
import kumahub.srs.PeerSync
import kumahub.srs.ReviewLimits
import kumahub.srs.Srs
import kumahub.srs.WordKey
import kumahub.srs.cardByKey
import kumahub.srs.mergeContexts
import kumahub.srs.putCard
import kumahub.srs.touchCard
import kumahub.srs.wire
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class CardApi(private val own: OwnCards, private val mediaDir: () -> File, private val log: (String) -> Unit = {},
              private val roots: List<String> = listOfNotNull(System.getProperty("user.home"), System.getProperty("java.io.tmpdir"), System.getenv("APPDATA"), System.getenv("LOCALAPPDATA"))) {
    companion object {
        const val MAX_MEDIA = 64L shl 20
        const val MAX_FILES = 50
        const val KEPT_ANSWERS = 50
        private val TYPES = setOf("mp3", "ogg", "opus", "wav", "m4a", "aac", "flac", "webm", "mp4", "webp", "jpg", "jpeg", "png", "gif", "avif")

        fun live(c: Srs.Card) = " ${c.tags} ".let { " ${Srs.DELETED} " !in it && " ${ReviewLimits.SUSPENDED} " !in it }

        fun state(c: Srs.Card) = when {
            " ${c.tags} ".contains(" ${Srs.DELETED} ") -> "deleted"
            " ${c.tags} ".contains(" ${ReviewLimits.SUSPENDED} ") -> "suspended"
            c.due == null -> "new"
            else -> "review"
        }
    }

    private val srs get() = own.srs

    fun find(key: String, word: String? = null): Srs.Card? =
        word?.let { srs.cardByKey(key, it) }
            ?: srs.db.query("SELECT id FROM cards WHERE word LIKE ? ORDER BY id", arrayOf("${word?.substringBefore('[')?.substringBefore(':').orEmpty()}%")) { it.long(0) }
                .asSequence().mapNotNull(srs::card).firstOrNull { PeerSync.keyOf(it) == key }

    fun card(c: Srs.Card): JSONObject? = srs.wire(c)?.put("id", c.id)?.let(memory(c))

    private fun memory(c: Srs.Card): (JSONObject) -> JSONObject = { o ->
        o.put("due", c.due ?: JSONObject.NULL).put("state", state(c)).put("stability", c.stability ?: JSONObject.NULL)
            .put("difficulty", c.difficulty ?: JSONObject.NULL).put("lastReview", c.lastReview ?: JSONObject.NULL)
    }

    fun queue(now: Long): JSONArray = JSONArray(own.due(now).mapNotNull(::card))

    fun rate(c: Srs.Card, rating: Int, id: Long, timeMs: Long = System.currentTimeMillis(), device: String = "") {
        require(rating in 1..4) { "rating 1-4" }
        require(id > 0) { "id: the review's own unique id" }
        check(live(c)) { "card deleted or suspended" }
        synchronized(srs.mineLock) {
            if (srs.db.query("SELECT 1 FROM revlog WHERE id = ? AND card = ?", arrayOf(id, c.id)) { 1 }.isEmpty()) {
                srs.rate(c.id, rating, now = timeMs, revlogId = id)
                saveAnswers(answers().apply { put(JSONObject().put("card", c.id).put("id", id).put("device", device)) })
            }
        }
    }

    private val answersFile get() = File(mediaDir().absoluteFile.parentFile, "local-answers.json")

    private fun answers(): JSONArray = runCatching { JSONArray(answersFile.readText()) }.getOrDefault(JSONArray())

    private fun saveAnswers(a: JSONArray) {
        val kept = JSONArray().apply { for (i in maxOf(0, a.length() - KEPT_ANSWERS) until a.length()) put(a.get(i)) }
        runCatching { answersFile.writeText(kept.toString()) }.onFailure { log("local answers not saved: $it") }
    }

    fun undo(device: String): JSONObject? = synchronized(srs.mineLock) {
        val a = answers()
        val i = (a.length() - 1 downTo 0).firstOrNull { a.getJSONObject(it).optString("device").let { d -> d.isEmpty() || d == device } } ?: return null
        val r = a.getJSONObject(i)
        a.remove(i)
        saveAnswers(a)
        val cardId = r.getLong("card")
        val last = srs.db.query("SELECT id FROM revlog WHERE card = ? ORDER BY time DESC, id DESC LIMIT 1", arrayOf("$cardId")) { it.long(0) }.firstOrNull()
        if (last != r.getLong("id")) return null
        srs.undo(cardId)
        srs.card(cardId)?.let(::card)
    }

    fun mediaFile(name: String): File? = File(mediaDir(), name).takeIf { CardWire.safe(name) && it.isFile }

    fun delete(key: String, word: String?): Srs.Card? = synchronized(srs.mineLock) {
        find(key, word)?.takeUnless(CardDelete::deleted)?.let { CardDelete.delete(srs, it.id) }
    }

    fun put(card: JSONObject): CardWire.Wire {
        val w = requireNotNull(CardWire.read(card)) { "card: CardWire JSON whose key matches its word" }
        synchronized(srs.mineLock) {
            srs.putCard(w, relay = true)
            find(w.key, w.word)?.let { c -> if (srs.mergeContexts(c.id, card.optJSONArray("contexts"), mediaDir()) > 0) srs.touchCard(c.id) }
        }
        return w
    }

    fun copy(path: String): Pair<String, String> {
        val f = File(path)
        val n = path.substringAfterLast('/').substringAfterLast('\\')
        if (path.startsWith("\\\\") || path.startsWith("//")) return n to "refused: network path"
        if (!f.isAbsolute) return n to "refused: not an absolute path"
        if (!CardWire.safe(n)) return n to "refused: name"
        if (n.substringAfterLast('.', "").lowercase() !in TYPES) return n to "refused: not audio, picture or video"
        if (!f.isFile) return n to "refused: no such file"
        if (link(f.toPath())) return n to "refused: link"
        if (!inside(f)) return n to "refused: outside your user and temp folders"
        if (f.length() > MAX_MEDIA) return n to "refused: over 64 MB"
        val dir = mediaDir().apply { mkdirs() }
        val target = File(dir, n)
        if (target.exists()) return n to if (target.length() == f.length()) "same" else "kept".also { log("card media $n: a different file with that name is kept") }
        val tmp = File.createTempFile(".$n.", ".part", dir)
        return try {
            f.copyTo(tmp, overwrite = true)
            if (tmp.length() > MAX_MEDIA) return n to "refused: over 64 MB"
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            n to "added"
        } catch (e: java.io.IOException) {
            n to if (target.exists()) "kept" else "refused: ${e.message}"
        } finally { tmp.delete() }
    }

    private fun inside(f: File): Boolean = runCatching { f.toPath().toRealPath() }.getOrNull()?.let { real ->
        roots.filter { it.isNotBlank() }.any { r -> runCatching { real.startsWith(File(r).toPath().toRealPath()) }.getOrDefault(false) }
    } ?: false

    private fun link(p: java.nio.file.Path): Boolean = Files.isSymbolicLink(p) || runCatching {
        !p.toRealPath().toString().equals(p.toAbsolutePath().parent.toRealPath().resolve(p.fileName.toString()).toString(), ignoreCase = true)
    }.getOrDefault(true)

    fun media(paths: JSONArray?): JSONObject {
        require((paths?.length() ?: 0) <= MAX_FILES) { "at most $MAX_FILES media files a request" }
        return JSONObject().apply { for (i in 0 until (paths?.length() ?: 0)) copy(paths!!.getString(i)).let { (n, s) -> put(n, s) } }
    }

    fun state(word: String, reading: String): JSONObject {
        val key = WordKey.lookupKey(word, reading) ?: return JSONObject().put("exists", false)
        val c = find(key, word) ?: return JSONObject().put("key", key).put("exists", false)
        return JSONObject().put("key", key).put("exists", true).let(memory(c))
    }

    fun addContext(key: String, word: String?, context: JSONObject): Boolean {
        val c = requireNotNull(find(key, word)) { "no card $key" }
        val image = context.optString("image").takeIf { !context.isNull("image") && it.isNotEmpty() }
        val name = image?.let { if (File(it).isAbsolute) copy(it).takeIf { r -> r.second == "added" || r.second == "same" }?.first else it }
        val x = JSONObject(context.toString()).put("time", context.optLong("time", System.currentTimeMillis())).put("image", name ?: JSONObject.NULL)
        return synchronized(srs.mineLock) { (srs.mergeContexts(c.id, JSONArray().put(x), mediaDir()) > 0).also { if (it) srs.touchCard(c.id) } }
    }

    fun import(o: JSONObject): JSONObject {
        val media = media(o.optJSONArray("media"))
        val cards = o.optJSONArray("cards") ?: JSONArray()
        var stored = 0
        for (i in 0 until cards.length()) runCatching { put(cards.getJSONObject(i)) }.onSuccess { stored++ }.onFailure { log("import card $i: $it") }
        val ids = HashMap<String, Long>()
        for (c in srs.cards()) PeerSync.keyOf(c)?.let { ids.putIfAbsent(it, c.id) }
        val reviews = o.optJSONArray("reviews") ?: JSONArray()
        val events = (0 until reviews.length()).mapNotNull { i ->
            val r = reviews.getJSONObject(i)
            ids[r.optString("key")]?.let { id -> JSONObject().put("id", r.getLong("id")).put("time", r.getLong("time")).put("ease", r.getInt("ease")).put("device", r.optString("device", "kumahon")) to id }
        }
        if (events.isNotEmpty()) synchronized(srs.mineLock) { srs.take(events) }
        return JSONObject().put("cards", stored).put("reviews", events.size).put("skipped", reviews.length() - events.size).put("media", media)
    }
}
