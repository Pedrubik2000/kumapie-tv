package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Base64
import io.github.pedrubik2000.kumapie.data.Lang
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AppAnkiConnect(private val context: Context, private val added: (Long, Map<String, String>) -> Unit = { _, _ -> }, private val browse: (Long) -> Unit = {}) {
    private val srs get() = Cards.get(context).srs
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
        "addNote" -> p.getJSONObject("note").let { n -> duplicate(n)?.let(::error); try { withMedia(n).let { f -> srs.mine(lang, f, tags(n)).also { added(it, f) } } } catch (e: IllegalStateException) { if (srs.existing(lang, fields(n)) != null) error(DUPLICATE) else throw e } }
        "updateNoteFields" -> p.getJSONObject("note").let { n -> check(srs.update(n.getLong("id"), fields(n), null)) { "note was not found: ${n.getLong("id")}" }; JSONObject.NULL }
        "getMediaFilesNames" -> glob(p.optString("pattern", "*")).let { re -> JSONArray(CardMedia.dir(context).list().orEmpty().filter { re.matches(it) }) }
        "storeMediaFile" -> store(p)
        "guiBrowse" -> JSONArray(find(p.getString("query")).map { it.id }.also { it.firstOrNull()?.let(browse) })
        "multi" -> JSONArray(list(p, "actions").map { answer(it) })
        else -> error("unsupported action: $action")
    }

    private fun find(query: String): List<AnkiCards.Note> {
        val terms = TOKEN.findAll(query).map { it.groupValues[1].ifEmpty { it.groupValues[2] } }.filter { it.isNotEmpty() && it != "or" && it != "and" }.toList()
        val split = terms.map { t -> t.split(COLON, limit = 2).map(::unescape) }
        val nids = split.firstOrNull { it.size == 2 && it[0] == "nid" }?.get(1)
        val wanted = split.mapNotNull { t ->
            when {
                t.size == 2 && t[0] in FIELDS -> t[0] to t[1]
                t.size == 2 && t[0] == "dupe" -> "Word" to t[1].substringAfter(',')
                t.size == 1 && !t[0].startsWith("-") && t[0] !in setOf("is", "or", "and") -> "Word" to t[0]
                else -> null
            }
        }
        val ivl = split.firstNotNullOfOrNull { t -> t.takeIf { it.size == 2 && it[0].startsWith("prop") }?.get(1)?.let { Regex("""ivl>=(\d+)""").find(it)?.groupValues?.get(1)?.toDouble() } }
        val all = srs.notes(SrsCards.PKG, if (nids != null) "nid:$nids" else "deck:${lang.deck}")
            .filter { n -> wanted.isEmpty() || wanted.any { (k, v) -> strip(n.fields[k]) == strip(v) } }
        if (ivl == null) return all
        val mature = cardsOf(all.map { it.id }).filter { (it.stability ?: 0.0) >= ivl }.map { it.noteId }.toSet()
        return all.filter { it.id in mature }
    }

    private fun notes(ids: List<Long>) = if (ids.isEmpty()) emptyList() else srs.notes(SrsCards.PKG, "nid:${ids.joinToString(",")}")

    private fun cardsOf(nids: List<Long>?) = when {
        nids == null -> srs.cards(SrsCards.PKG, "deck:${lang.deck}")
        nids.isEmpty() -> emptyList()
        else -> srs.cards(SrsCards.PKG, "nid:${nids.joinToString(",")}")
    }

    private fun info(n: AnkiCards.Note, cards: List<Long>) = JSONObject().put("noteId", n.id).put("modelName", model).put("tags", JSONArray(n.tags.toList()))
        .put("fields", fieldsJson(n)).put("cards", JSONArray(cards))

    private fun cardInfo(c: AnkiCards.Card) = JSONObject().put("cardId", c.id).put("note", c.noteId).put("deckName", lang.deck)
        .put("modelName", model).put("due", c.due).put("reps", c.reps).put("lapses", c.lapses)
        .put("fields", notes(listOf(c.noteId)).firstOrNull()?.let(::fieldsJson) ?: JSONObject())

    private fun fieldsJson(n: AnkiCards.Note) = JSONObject().apply {
        FIELDS.forEachIndexed { i, k -> put(k, JSONObject().put("value", n.fields[k].orEmpty()).put("order", i)) }
    }

    private fun duplicate(n: JSONObject): String? = when {
        n.optString("deckName", lang.deck) != lang.deck -> "deck was not found: ${n.optString("deckName")}"
        n.optString("modelName", model) != model -> "model was not found: ${n.optString("modelName")}"
        strip(fields(n)["Word"]).isEmpty() -> "cannot create note because it is empty"
        srs.existing(lang, fields(n)) != null -> DUPLICATE
        else -> null
    }

    private fun fields(n: JSONObject): Map<String, String> = n.getJSONObject("fields").let { f ->
        f.keys().asSequence().associateWith { k ->
            val v = f.getString(k).replace("[sound:", "[audio:")
            if (k in SrsCards.MEDIA_FIELDS) v else android.text.Html.fromHtml(v.replace(IMG, ""), android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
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
        val tmp = File.createTempFile("hd-media", "." + name.substringAfterLast('.', "bin"), context.cacheDir)
        try {
            when {
                p.has("data") -> tmp.writeBytes(Base64.decode(p.getString("data"), Base64.DEFAULT))
                p.optString("url").startsWith("https://") -> java.net.URL(p.getString("url")).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                else -> error("storeMediaFile needs data or an https url")
            }
            return srs.addMedia(SrsCards.PKG, tmp, name.substringBeforeLast('.'))
        } finally {
            tmp.delete()
        }
    }

    private fun ids(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getLong(it) } }
    private fun list(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun strip(v: String?) = v.orEmpty().replace(Regex("<[^>]*>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()
    private fun unescape(v: String) = v.replace(Regex("""\\(.)"""), "$1")
    private fun glob(p: String) = Regex(p.split('*').joinToString(".*") { Regex.escape(it) })

    private companion object {
        const val VERSION = 6
        const val ID = 1L
        val FIELDS = listOf("Word") + (SrsCards.fieldNames() - "Word")
        val IMG = Regex("<img[^>]*>", RegexOption.IGNORE_CASE)
        const val DUPLICATE = "cannot create note because it is a duplicate"
        val TOKEN = Regex(""""((?:\\.|[^"\\])*)"|([^\s()"]+)""")
        val COLON = Regex("""(?<!\\):""")
    }
}
