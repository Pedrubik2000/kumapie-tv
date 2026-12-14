package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import kumahub.srs.Srs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AnkiConnect(private val store: Store, private val added: (Long, Map<String, String>) -> Unit = { _, _ -> }, private val browse: (Long) -> Unit = {}, private val urls: Boolean = true) {
    data class Note(val id: Long, val fields: Map<String, String>, val tags: Set<String>)
    data class Card(val id: Long, val noteId: Long, val stability: Double?, val due: Long, val reps: Int, val lapses: Int)

    interface Store {
        fun notes(nids: List<Long>?): List<Note>
        fun cards(nids: List<Long>?): List<Card>
        fun existing(f: Map<String, String>): Long?
        fun mine(f: Map<String, String>, tags: String): Long
        fun update(nid: Long, f: Map<String, String>): Boolean
        fun addMedia(file: File, name: String): String
        fun mediaNames(): List<String>
        val tmp: File
        fun plain(html: String): String = AnkiConnect.plain(html)
    }

    class Own(private val own: () -> OwnCards, private val mediaDir: File, override val tmp: File) : Store {
        private val srs get() = own().srs
        override fun notes(nids: List<Long>?) = srs.cards(nids).map(::note)
        override fun cards(nids: List<Long>?) = srs.cards(nids).let { cs ->
            val counts = srs.counts(cs.map { it.id })
            cs.map { c -> (counts[c.id] ?: (0 to 0)).let { (reps, lapses) -> Card(c.id, c.note, c.stability, (c.due ?: 0) / 1000, reps, lapses) } }
        }
        override fun existing(f: Map<String, String>) = own().existing(f)
        override fun mine(f: Map<String, String>, tags: String) = synchronized(srs.mineLock) {
            check(existing(f) == null) { DUPLICATE }
            own().add(f, tags)
        }
        override fun update(nid: Long, f: Map<String, String>): Boolean {
            val c = srs.cards(listOf(nid)).firstOrNull() ?: return false
            val all = note(c).fields + f
            srs.updateCard(c.id, OwnCards.text(all["Word"]), OwnCards.text(all["Sentence"]), OwnCards.text(all[MinedCard.DEF_BI]), OwnCards.rest(all), c.tags)
            return true
        }
        override fun addMedia(file: File, name: String): String {
            val n = name.replace(Regex("[^\\w.-]+"), "_") + "." + file.extension
            file.copyTo(File(mediaDir.apply { mkdirs() }, n), overwrite = true)
            return n
        }
        override fun mediaNames() = mediaDir.list().orEmpty().toList()

        private fun note(c: Srs.Card) = Note(c.note, OwnCards.fields(c), c.tags.split(' ').filter { it.isNotEmpty() }.toSet())
    }

    private val lang = Lang.JAPANESE
    private val model = lang.noteTypes.first()

    fun answer(request: JSONObject): JSONObject = runCatching { JSONObject().put("result", run(request.getString("action"), request.optJSONObject("params") ?: JSONObject())).put("error", JSONObject.NULL) }
        .getOrElse { JSONObject().put("result", JSONObject.NULL).put("error", it.message ?: it.toString()) }

    private fun run(action: String, p: JSONObject): Any = when (action) {
        "version" -> VERSION
        "requestPermission" -> JSONObject().put("permission", "granted").put("requireApikey", false).put("version", VERSION)
        "deckNames" -> JSONArray(listOf(lang.deck))
        "deckNamesAndIds" -> JSONObject().put(lang.deck, ID)
        "modelNames" -> JSONArray(listOf(model))
        "modelNamesAndIds" -> JSONObject().put(model, ID)
        "modelFieldNames" -> JSONArray(FIELDS).also { require(p.getString("modelName") == model) { "model was not found: ${p.getString("modelName")}" } }
        "findNotes" -> JSONArray(find(p.getString("query")).map { it.id })
        "findCards" -> JSONArray(cardsOf(find(p.getString("query")).map { it.id }).map { it.id })
        "notesInfo" -> notes(ids(p, "notes")).let { ns -> val cards = cardsOf(ns.map { it.id }).groupBy({ it.noteId }, { it.id }); JSONArray(ns.map { info(it, cards[it.id].orEmpty()) }) }
        "cardsInfo" -> ids(p, "cards").toSet().let { want -> JSONArray(cardsOf(null).filter { it.id in want }.map(::cardInfo)) }
        "canAddNotes" -> JSONArray(list(p, "notes").map { duplicate(it) == null })
        "canAddNotesWithErrorDetail" -> JSONArray(list(p, "notes").map { n ->
            duplicate(n)?.let { JSONObject().put("canAdd", false).put("error", it) } ?: JSONObject().put("canAdd", true)
        })
        "addNote" -> p.getJSONObject("note").let { n -> duplicate(n)?.let(::error); try { withMedia(n).let { f -> store.mine(f, tags(n)).also { added(it, f) } } } catch (e: IllegalStateException) { if (store.existing(fields(n)) != null) error(DUPLICATE) else throw e } }
        "updateNoteFields" -> p.getJSONObject("note").let { n -> check(store.update(n.getLong("id"), fields(n))) { "note was not found: ${n.getLong("id")}" }; JSONObject.NULL }
        "getMediaFilesNames" -> glob(p.optString("pattern", "*")).let { re -> JSONArray(store.mediaNames().filter { re.matches(it) }) }
        "storeMediaFile" -> store(p)
        "guiBrowse" -> JSONArray(find(p.getString("query")).map { it.id }.also { it.firstOrNull()?.let(browse) })
        "multi" -> JSONArray(list(p, "actions").map { answer(it) })
        else -> error("unsupported action: $action")
    }

    private fun find(query: String): List<Note> {
        val terms = TOKEN.findAll(query).map { it.groupValues[1].ifEmpty { it.groupValues[2] } }.filter { it.isNotEmpty() && it != "or" && it != "and" }.toList()
        val split = terms.map { t -> t.split(COLON, limit = 2).map(::unescape) }
        val nids = split.firstOrNull { it.size == 2 && it[0] == "nid" }?.get(1)?.split(',')?.mapNotNull { it.trim().toLongOrNull() }
        val wanted = split.mapNotNull { t ->
            when {
                t.size == 2 && t[0] in FIELDS -> t[0] to t[1]
                t.size == 2 && t[0] == "dupe" -> "Word" to t[1].substringAfter(',')
                t.size == 1 && !t[0].startsWith("-") && t[0] !in setOf("is", "or", "and") -> "Word" to t[0]
                else -> null
            }
        }
        val ivl = split.firstNotNullOfOrNull { t -> t.takeIf { it.size == 2 && it[0].startsWith("prop") }?.get(1)?.let { Regex("""ivl>=(\d+)""").find(it)?.groupValues?.get(1)?.toDouble() } }
        val all = store.notes(nids).filter { n -> wanted.isEmpty() || wanted.any { (k, v) -> strip(n.fields[k]) == strip(v) } }
        if (ivl == null) return all
        val mature = cardsOf(all.map { it.id }).filter { (it.stability ?: 0.0) >= ivl }.map { it.noteId }.toSet()
        return all.filter { it.id in mature }
    }

    private fun notes(ids: List<Long>) = if (ids.isEmpty()) emptyList() else store.notes(ids)

    private fun cardsOf(nids: List<Long>?) = if (nids?.isEmpty() == true) emptyList() else store.cards(nids)

    private fun info(n: Note, cards: List<Long>) = JSONObject().put("noteId", n.id).put("modelName", model).put("tags", JSONArray(n.tags.toList()))
        .put("fields", fieldsJson(n)).put("cards", JSONArray(cards))

    private fun cardInfo(c: Card) = JSONObject().put("cardId", c.id).put("note", c.noteId).put("deckName", lang.deck)
        .put("modelName", model).put("due", c.due).put("reps", c.reps).put("lapses", c.lapses)
        .put("fields", notes(listOf(c.noteId)).firstOrNull()?.let(::fieldsJson) ?: JSONObject())

    private fun fieldsJson(n: Note) = JSONObject().apply {
        FIELDS.forEachIndexed { i, k -> put(k, JSONObject().put("value", n.fields[k].orEmpty()).put("order", i)) }
    }

    private fun duplicate(n: JSONObject): String? = when {
        n.optString("deckName", lang.deck) != lang.deck -> "deck was not found: ${n.optString("deckName")}"
        n.optString("modelName", model) != model -> "model was not found: ${n.optString("modelName")}"
        strip(fields(n)["Word"]).isEmpty() -> "cannot create note because it is empty"
        store.existing(fields(n)) != null -> DUPLICATE
        else -> null
    }

    private fun fields(n: JSONObject): Map<String, String> = n.getJSONObject("fields").let { f ->
        f.keys().asSequence().associateWith { k ->
            val v = f.getString(k).replace("[sound:", "[audio:")
            if (k in OwnCards.MEDIA_FIELDS) v else store.plain(v.replace(IMG, ""))
        }
    }

    private fun withMedia(n: JSONObject): Map<String, String> {
        val f = fields(n).toMutableMap()
        for ((key, tag) in listOf("audio" to { m: String -> "[audio:$m]" }, "picture" to { m: String -> "<img src=\"$m\">" })) {
            val items = n.optJSONArray(key) ?: continue
            for (item in (0 until items.length()).map { items.getJSONObject(it) }) {
                val name = store(item)
                val targets = item.optJSONArray("fields") ?: continue
                for (t in (0 until targets.length()).map { targets.getString(it) }) f[t] = f[t].orEmpty() + tag(name)
            }
        }
        return f
    }

    private fun tags(n: JSONObject) = n.optJSONArray("tags")?.let { a -> (0 until a.length()).joinToString(" ") { a.getString(it) } }.orEmpty()

    private fun store(p: JSONObject): String {
        val name = p.getString("filename")
        val tmp = File.createTempFile("hd-media", "." + name.substringAfterLast('.', "bin"), store.tmp)
        try {
            when {
                p.has("data") -> tmp.writeBytes(java.util.Base64.getMimeDecoder().decode(p.getString("data")))
                urls && p.optString("url").startsWith("https://") -> java.net.URL(p.getString("url")).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                else -> error("storeMediaFile needs data or an https url")
            }
            return store.addMedia(tmp, name.substringBeforeLast('.'))
        } finally {
            tmp.delete()
        }
    }

    private fun ids(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getLong(it) } }
    private fun list(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun strip(v: String?) = v.orEmpty().replace(Regex("<[^>]*>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()
    private fun unescape(v: String) = v.replace(Regex("""\\(.)"""), "$1")
    private fun glob(p: String) = Regex(p.split('*').joinToString(".*") { Regex.escape(it) })

    companion object {
        private const val VERSION = 6
        private const val ID = 1L
        private val FIELDS = listOf("Word") + (OwnCards.fieldNames() - "Word")
        private val IMG = Regex("<img[^>]*>", RegexOption.IGNORE_CASE)
        const val DUPLICATE = "cannot create note because it is a duplicate"
        private val TOKEN = Regex(""""((?:\\.|[^"\\])*)"|([^\s()"]+)""")
        private val COLON = Regex("""(?<!\\):""")
        private val SPACE = Regex("""\s+""")
        private val BLOCK = Regex("""<br\s*/?>|</?(?:p|div|li|tr|td|th|ul|ol|table|h\d)\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val TAG = Regex("<[^>]*>")
        private val LINES = Regex(""" *\n[ \n]*""")
        private val ENTITY = Regex("""&(#[xX][0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")
        private val NAMED = mapOf("nbsp" to " ", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "amp" to "&",
            "hellip" to "…", "mdash" to "—", "ndash" to "–", "ensp" to " ", "emsp" to " ", "middot" to "·")

        fun plain(html: String): String = html.replace(SPACE, " ").replace(BLOCK, "\n").replace(TAG, "").replace(ENTITY) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#") -> (if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull())
                    ?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }.orEmpty()
                else -> NAMED[e] ?: m.value
            }
        }.replace(LINES, "\n").trim()
    }
}
