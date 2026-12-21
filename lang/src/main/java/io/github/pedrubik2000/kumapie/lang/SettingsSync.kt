package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kumahub.srs.ReviewLimits
import org.json.JSONObject
import java.io.File

object SettingsSync {
    const val PART = "settings"
    private const val APP = "kumapie."
    const val NEW_PER_DAY = "review_new_per_day"
    const val MAX_PER_DAY = "review_max_per_day"
    const val NEW_ORDER = "review_new_order"
    private val SHARED = mapOf("rd_token" to "shared.rd_token", "anilist_token" to "shared.anilist_token",
        NEW_PER_DAY to ReviewLimits.NEW, MAX_PER_DAY to ReviewLimits.MAX, NEW_ORDER to ReviewLimits.ORDER)
    private val SECRETS = setOf("rd_token", "anilist_token")
    private val MINE = setOf(
        "anilist_user", "anilist_format", "anilist_viewer", "anilist_logged_out", "jimaku_key", "tmdb_key",
        "addons", "torrents_on", "ui_lang", "speaks", "learning", "skip_songs", "song_lyrics",
        "play_through_known", "pause_at_scene_start", "pause_at_scene_end", "slow", "seek_step", "subtitles", "plain_words",
        "frequency_style", "accent", "series_characters", "show_help", "blur_unwatched", "anki_known_days", AudioSources.KEY,
        io.github.pedrubik2000.kumapie.data.HomeSort.WATCHING_KEY, io.github.pedrubik2000.kumapie.data.HomeSort.PLANNING_KEY,
    )
    private val PREFIXES = listOf(DictFollow.REMOVED, io.github.pedrubik2000.kumapie.data.ContinueHidden.PREFIX, "anki_decks_", "anki_word_", "anki_reading_", "jiten_choice_", io.github.pedrubik2000.kumapie.data.JimakuRelease.ALWAYS, io.github.pedrubik2000.kumapie.data.JimakuRelease.ENTRY)

    fun name(key: String): String? = SHARED[key] ?: if (key in MINE || PREFIXES.any { key.startsWith(it) }) APP + key else null

    fun key(name: String): String? =
        SHARED.entries.firstOrNull { it.value == name }?.key ?: name.removePrefix(APP).takeIf { name.startsWith(APP) && name(it) == name }

    fun limits(prefs: SharedPreferences): ReviewLimits = ReviewLimits.from { n -> key(n)?.let { prefs.all[it]?.toString() } }

    private fun sync(state: File, device: String = "", now: Long = 0L) = kumahub.settings.SettingsSync(state, { device }, ::name, ::key, { now })

    fun timed(prefs: SharedPreferences, state: File, now: Long): Map<String, Pair<Any?, Long>> {
        val saved = runCatching { JSONObject(state.readText()) }.getOrDefault(JSONObject())
        return prefs.all.filter { (k, v) -> name(k) != null && !(k in SECRETS && (v as? String).isNullOrBlank()) }.mapValues { (k, v) ->
            val was = saved.optJSONObject(name(k)!!)
            v to (was?.takeIf { it.opt("v")?.toString() == kumahub.setup.SetupCopy.encode(v).toString() }?.optLong("t") ?: now)
        }
    }

    private val taken: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun took(key: String): Boolean = taken.remove(key)

    fun pending(prefs: SharedPreferences, state: File, key: String): Boolean {
        val name = name(key) ?: return false
        val was = runCatching { JSONObject(state.readText()) }.getOrNull()?.optJSONObject(name)?.opt("v")?.takeIf { it != JSONObject.NULL }
        val v = prefs.all[key] ?: return was != null
        return was?.toString() != kumahub.setup.SetupCopy.encode(v).toString()
    }

    fun outgoing(prefs: SharedPreferences, state: File, device: String, now: Long): JSONObject =
        sync(state, device, now).outgoing(keepSecrets(prefs.all, state)).also { HdSync.outgoing(it) }

    internal fun keepSecrets(all: Map<String, Any?>, state: File): Map<String, Any?> {
        val blank = SECRETS.filter { (all[it] as? String).isNullOrBlank() }
        if (blank.isEmpty()) return all
        val saved = runCatching { JSONObject(state.readText()) }.getOrDefault(JSONObject())
        return all - blank.toSet() + blank.mapNotNull { k -> (saved.optJSONObject(name(k)!!)?.opt("v") as? String)?.let { k to it } }
    }

    fun incoming(prefs: SharedPreferences, state: File, theirs: JSONObject?): Set<String> {
        HdSync.incoming(theirs)
        val all = prefs.all
        val edit = prefs.edit()
        return sync(state).incoming(theirs, all) { changes -> taken += changes.keys; changes.filterNot { (k, v) -> put(edit, k, v, all[k]) }.keys.also { edit.commit() } }
    }

    private fun put(edit: SharedPreferences.Editor, k: String, v: Any?, current: Any?): Boolean = when {
        v == null -> { edit.remove(k); true }
        v is Boolean && (current == null || current is Boolean) -> { edit.putBoolean(k, v); true }
        v is String && (current == null || current is String) -> { edit.putString(k, v); true }
        v is Number && (current == null || current is Int) -> { edit.putInt(k, v.toInt()); true }
        v is List<*> && (current == null || current is Collection<*>) -> { edit.putStringSet(k, v.map { it.toString() }.toSet()); true }
        else -> false
    }
}
