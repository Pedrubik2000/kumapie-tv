package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONObject

object CopiedList {
    private const val KEY = "onb_copied_lines"

    fun label(part: String) = when (part) {
        "anilist" -> "AniList"
        "keys" -> tr("Keys")
        "colouring" -> tr("Word colouring")
        "languages" -> tr("Languages")
        else -> part
    }

    fun save(prefs: SharedPreferences, summary: Map<String, String>, parts: Set<String>) {
        val o = JSONObject()
        summary.filterKeys { it in parts && it != Onboarding.SYNC }.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(KEY, o.toString()).apply()
    }

    fun lines(prefs: SharedPreferences): List<String> {
        val o = runCatching { JSONObject(prefs.getString(KEY, "{}").orEmpty()) }.getOrDefault(JSONObject())
        return listOf("anilist", "keys", "colouring", "languages").filter { o.has(it) }
            .map { p -> o.getString(p).let { if (it.isBlank()) label(p) else label(p) + ": " + it } }
    }

    fun clear(prefs: SharedPreferences) = prefs.edit().remove(KEY).apply()
}
