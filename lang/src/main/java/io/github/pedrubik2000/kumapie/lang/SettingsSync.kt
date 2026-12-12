package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kumahub.srs.ReviewLimits
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object SettingsSync {
    const val PART = "settings"
    private const val APP = "kumapie."
    const val NEW_PER_DAY = "review_new_per_day"
    const val MAX_PER_DAY = "review_max_per_day"
    const val NEW_ORDER = "review_new_order"
    private val SHARED = mapOf("rd_token" to "shared.rd_token", "anilist_token" to "shared.anilist_token", DictOrder.KEY to "shared.dict_order", DictProfiles.KEY to "shared.dict_profiles",
        NEW_PER_DAY to ReviewLimits.NEW, MAX_PER_DAY to ReviewLimits.MAX, NEW_ORDER to ReviewLimits.ORDER)
    private val MINE = setOf(
        "anilist_user", "anilist_format", "anilist_viewer", "anilist_logged_out", "jimaku_key", "tmdb_key",
        "addons", "torrents_on", "ui_lang", "speaks", "learning", "skip_songs", "song_lyrics",
        "play_through_known", "pause_at_scene_start", "pause_at_scene_end", "slow", "seek_step", "subtitles", "plain_words",
        "frequency_style", "accent", "series_characters", "show_help", "blur_unwatched", AudioSources.KEY,
    )
    private val PREFIXES = listOf("anki_decks_", "anki_word_", "anki_reading_", "jiten_choice_")

    fun name(key: String): String? = SHARED[key] ?: if (key in MINE || PREFIXES.any { key.startsWith(it) }) APP + key else null

    fun key(name: String): String? =
        SHARED.entries.firstOrNull { it.value == name }?.key ?: name.removePrefix(APP).takeIf { name.startsWith(APP) && name(it) == name }

    fun limits(prefs: SharedPreferences): ReviewLimits = ReviewLimits.from { n -> key(n)?.let { prefs.all[it]?.toString() } }

    fun outgoing(prefs: SharedPreferences, state: File, device: String, now: Long): JSONObject {
        val first = !state.exists()
        val old = read(state)
        val all = prefs.all
        val names = old.keys().asSequence().mapNotNull { n -> key(n)?.let { n to it } }.toMap() + all.keys.mapNotNull { k -> name(k)?.let { it to k } }
        val out = JSONObject()
        for ((n, k) in names) {
            val v = json(all[k])
            val was = old.optJSONObject(n)
            out.put(n, if (was != null && same(was.opt("v"), v)) was else JSONObject().put("v", v).put("t", if (first) -1L else now).put("by", device))
        }
        state.parentFile?.mkdirs()
        state.replaceText(out.toString())
        HdSync.outgoing(out)
        return out
    }

    fun incoming(prefs: SharedPreferences, state: File, theirs: JSONObject?): Set<String> {
        HdSync.incoming(theirs)
        return synchronized(DictProfiles.LOCK) { incomingLocked(prefs, state, theirs) }
    }

    private fun incomingLocked(prefs: SharedPreferences, state: File, theirs: JSONObject?): Set<String> {
        if (theirs == null || theirs.length() == 0) return emptySet()
        val mine = read(state)
        val all = prefs.all
        val edit = prefs.edit()
        val changed = mutableSetOf<String>()
        for (n in theirs.keys()) {
            val k = key(n) ?: continue
            val e = theirs.optJSONObject(n) ?: continue
            val m = mine.optJSONObject(n)
            if (m != null && !newer(e, m)) continue
            val v = e.opt("v").let { if (k == DictProfiles.KEY && it is String) DictProfiles.merge(all[k] as? String, it) else it }
            if (!same(json(all[k]), v)) { if (!put(edit, k, v, all[k])) continue; changed += k }
            mine.put(n, e)
        }
        edit.commit()
        state.parentFile?.mkdirs()
        state.replaceText(mine.toString())
        if (DictProfiles.KEY in changed) DictProfiles.version.value++
        return changed
    }

    private fun read(state: File) = runCatching { JSONObject(state.readText()) }.getOrDefault(JSONObject())

    private fun newer(a: JSONObject, b: JSONObject): Boolean {
        if (a.optLong("t") != b.optLong("t")) return a.optLong("t") > b.optLong("t")
        if (blank(a.opt("v")) != blank(b.opt("v"))) return blank(b.opt("v"))
        return a.optString("by") > b.optString("by")
    }

    private fun blank(v: Any?) = v == null || v == JSONObject.NULL || v == "" || v == "[]" || (v is JSONArray && v.length() == 0)

    private fun json(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Collection<*> -> JSONArray(v.map { it.toString() }.sorted())
        else -> v
    }

    private fun same(a: Any?, b: Any?) = JSONArray().put(a ?: JSONObject.NULL).toString() == JSONArray().put(b ?: JSONObject.NULL).toString()

    private fun put(edit: SharedPreferences.Editor, k: String, v: Any?, current: Any?): Boolean = when {
        v == null || v == JSONObject.NULL -> { edit.remove(k); true }
        v is Boolean && (current == null || current is Boolean) -> { edit.putBoolean(k, v); true }
        v is String && (current == null || current is String) -> { edit.putString(k, v); true }
        v is Number && (current == null || current is Int) -> { edit.putInt(k, v.toInt()); true }
        v is JSONArray && (current == null || current is Collection<*>) -> { edit.putStringSet(k, List(v.length()) { v.getString(it) }.toSet()); true }
        else -> false
    }
}
