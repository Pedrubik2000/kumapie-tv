package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Base64
import io.github.pedrubik2000.kumapie.data.Lang
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AppAnkiConnect(private val context: Context) {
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
        "notesInfo" -> JSONArray(notes(ids(p, "notes")).map(::info))
        "cardsInfo" -> ids(p, "cards").toSet().let { want -> JSONArray(cardsOf(null).filter { it.id in want }.map(::cardInfo)) }
        "canAddNotes" -> JSONArray(list(p, "notes").map { duplicate(it) == null })
        "canAddNotesWithErrorDetail" -> JSONArray(list(p, "notes").map { n ->
            duplicate(n)?.let { JSONObject().put("canAdd", false).put("error", it) } ?: JSONObject().put("canAdd", true)
        })
        "addNote" -> p.getJSONObject("note").let { n -> srs.mine(lang, fields(n), tags(n)) }
        "updateNoteFields" -> p.getJSONObject("note").let { n -> srs.update(n.getLong("id"), fields(n), null); JSONObject.NULL }
        "storeMediaFile" -> store(p)
        "guiBrowse" -> JSONArray()
        "multi" -> JSONArray(list(p, "actions").map { answer(it) })
        else -> error("unsupported action: $action")
    }

    private fun find(query: String): List<AnkiCards.Note> {
        val terms = Regex(""""([^"]*)"|(\S+)""").findAll(query).map { it.groupValues[1].ifEmpty { it.groupValues[2] } }.toList()
        val wanted = terms.mapNotNull { t -> t.split(':', limit = 2).takeIf { it.size == 2 && it[0] in FIELDS }?.let { it[0] to it[1] } }
        val nids = terms.firstOrNull { it.startsWith("nid:") }
        val all = srs.notes(SrsCards.PKG, nids ?: "deck:${lang.deck}")
        return all.filter { n -> wanted.all { (k, v) -> strip(n.fields[k]) == strip(v) } }
    }

    private fun notes(ids: List<Long>) = if (ids.isEmpty()) emptyList() else srs.notes(SrsCards.PKG, "nid:${ids.joinToString(",")}")

    private fun cardsOf(nids: List<Long>?) = when {
        nids == null -> srs.cards(SrsCards.PKG, "deck:${lang.deck}")
        nids.isEmpty() -> emptyList()
        else -> srs.cards(SrsCards.PKG, "nid:${nids.joinToString(",")}")
    }

    private fun info(n: AnkiCards.Note) = JSONObject().put("noteId", n.id).put("modelName", model).put("tags", JSONArray(n.tags.toList()))
        .put("fields", fieldsJson(n)).put("cards", JSONArray(cardsOf(listOf(n.id)).map { it.id }))

    private fun cardInfo(c: AnkiCards.Card) = JSONObject().put("cardId", c.id).put("note", c.noteId).put("deckName", lang.deck)
        .put("modelName", model).put("due", c.due).put("reps", c.reps).put("lapses", c.lapses)
        .put("fields", notes(listOf(c.noteId)).firstOrNull()?.let(::fieldsJson) ?: JSONObject())

    private fun fieldsJson(n: AnkiCards.Note) = JSONObject().apply {
        FIELDS.forEachIndexed { i, k -> put(k, JSONObject().put("value", n.fields[k].orEmpty()).put("order", i)) }
    }

    private fun duplicate(n: JSONObject): String? = when {
        n.optString("deckName", lang.deck) != lang.deck -> "deck was not found: ${n.optString("deckName")}"
        srs.existing(lang, fields(n)) != null -> "cannot create note because it is a duplicate"
        else -> null
    }

    private fun fields(n: JSONObject): Map<String, String> = n.getJSONObject("fields").let { f ->
        f.keys().asSequence().associateWith { f.getString(it).replace("[sound:", "[audio:") }
    }

    private fun tags(n: JSONObject) = n.optJSONArray("tags")?.let { a -> (0 until a.length()).joinToString(" ") { a.getString(it) } }.orEmpty()

    private fun store(p: JSONObject): String {
        val name = p.getString("filename")
        val tmp = File.createTempFile("hd-media", null, context.cacheDir)
        try {
            when {
                p.has("data") -> tmp.writeBytes(Base64.decode(p.getString("data"), Base64.DEFAULT))
                p.optString("url").startsWith("https://") -> java.net.URL(p.getString("url")).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                else -> error("storeMediaFile needs data or an https url")
            }
            return srs.addMedia(SrsCards.PKG, tmp, name)
        } finally {
            tmp.delete()
        }
    }

    private fun ids(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getLong(it) } }
    private fun list(p: JSONObject, key: String) = p.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun strip(v: String?) = v.orEmpty().replace(Regex("<[^>]*>"), "").trim()

    private companion object {
        const val VERSION = 6
        const val ID = 1L
        val FIELDS = listOf("Word") + (SrsCards.fieldNames() - "Word")
    }
}
