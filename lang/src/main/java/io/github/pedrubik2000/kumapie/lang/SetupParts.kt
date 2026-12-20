package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject

object SetupParts {
    private val ANKI = listOf("anki_decks_", "anki_word_", "anki_reading_")
    val rules: Map<String, (String) -> Boolean> = mapOf(
        "anilist" to { k -> k in setOf("anilist_token", "anilist_user", "anilist_format", "anilist_viewer") },
        "keys" to { k -> k in setOf("rd_token", "jimaku_key", "addons", "torrents_on") },
        "colouring" to { k -> k == "plain_words" || isAnki(k) || k.startsWith("jiten_choice_") },
        "languages" to { k -> k in setOf("ui_lang", "speaks", "learning") },
    )

    fun isAnki(k: String) = k == "anki_source" || ANKI.any { k.startsWith(it) }

    fun build(all: Map<String, *>): JSONObject {
        val parts = JSONObject()
        rules.forEach { (name, wants) ->
            val part = JSONObject()
            all.filter { (k, v) -> wants(k) && v != null && !(v is String && v.isBlank()) }.forEach { (k, v) -> part.put(k, if (v is Collection<*>) JSONArray(v.toList()) else v) }
            val signedOut = name == "anilist" && (all["anilist_logged_out"] == true || !part.has("anilist_token"))
            if (part.length() > 0 && !signedOut) parts.put(name, part)
        }
        val summary = JSONObject().apply { parts.keys().forEach { put(it, line(it, parts.getJSONObject(it))) } }
        return JSONObject().put("parts", parts).put("summary", summary)
    }

    private fun line(part: String, o: JSONObject): String = when (part) {
        "anilist" -> o.optString("anilist_user")
        "keys" -> listOf("jimaku_key" to "Jimaku", "rd_token" to "Real-Debrid", "addons" to "addons").filter { o.has(it.first) }.joinToString(", ") { it.second }
        "languages" -> listOf(o.optString("speaks"), o.optJSONArray("learning")?.let { a -> (0 until a.length()).joinToString(",") { a.getString(it) } }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
        else -> listOfNotNull(o.optString("anki_source").takeIf { it.isNotEmpty() && it != "none" }, "Jiten".takeIf { o.keys().asSequence().any { k -> k.startsWith("jiten_choice_") } },
            "plain words".takeIf { o.optBoolean("plain_words") }).joinToString(", ")
    }
}
