package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import org.json.JSONObject

fun pickKey(id: String) = "pick_" + Addons.titleOf(id)

fun SharedPreferences.rememberFile(query: Map<String, String>) {
    val id = query["id"].orEmpty()
    if (id.isNotEmpty() && !query["url"].isNullOrEmpty()) edit().putString(pickKey(id), JSONObject().put("id", id).put("query", JSONObject(query)).toString()).apply()
}

fun SharedPreferences.fileUsed(id: String): Map<String, String>? = getString(pickKey(id), null)
    ?.let { s -> runCatching { JSONObject(s).takeIf { it.getString("id") == id }?.getJSONObject("query")?.let { j -> j.keys().asSequence().associateWith(j::getString) } }.getOrNull() }

fun SharedPreferences.forgetFile(id: String) {
    if (fileUsed(id) != null) edit().remove(pickKey(id)).apply()
}
