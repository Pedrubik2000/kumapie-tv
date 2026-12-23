package io.github.pedrubik2000.kumapie.settings

import kumahub.srs.ReviewLimits
import org.json.JSONObject
import java.io.File
import java.io.IOException

interface SettingsStore {
    fun snapshot(): Map<String, Any?>
    fun commit(changes: Map<String, Any?>): Boolean
}

class SettingsPersistence(appKeys: Set<String>, appPrefixes: List<String>) {
    companion object {
        const val PART = "settings"
        private const val APP = "kumapie."
        const val NEW_PER_DAY = "review_new_per_day"
        const val MAX_PER_DAY = "review_max_per_day"
        const val NEW_ORDER = "review_new_order"
    }

    private val SHARED = mapOf("rd_token" to "shared.rd_token", "anilist_token" to "shared.anilist_token",
        NEW_PER_DAY to ReviewLimits.NEW, MAX_PER_DAY to ReviewLimits.MAX, NEW_ORDER to ReviewLimits.ORDER)
    private val SECRETS = setOf("rd_token", "anilist_token")
    private val MINE = setOf(
        "anilist_user", "anilist_format", "anilist_viewer", "anilist_logged_out", "jimaku_key", "tmdb_key",
        "addons", "torrents_on", "ui_lang", "speaks", "learning", "skip_songs", "song_lyrics",
        "play_through_known", "pause_at_scene_start", "pause_at_scene_end", "slow", "seek_step", "subtitles", "plain_words",
        "frequency_style", "accent", "series_characters", "show_help", "blur_unwatched", "anki_known_days",
    ) + appKeys
    private val PREFIXES = listOf("anki_decks_", "anki_word_", "anki_reading_", "jiten_choice_") + appPrefixes

    fun name(key: String): String? = SHARED[key] ?: if (key in MINE || PREFIXES.any { key.startsWith(it) }) APP + key else null

    fun key(name: String): String? =
        SHARED.entries.firstOrNull { it.value == name }?.key ?: name.removePrefix(APP).takeIf { name.startsWith(APP) && name(it) == name }

    private fun sync(state: File, device: String = "", now: Long = 0L) = kumahub.settings.SettingsSync(state, { device }, ::name, ::key, { now })

    @Synchronized
    fun timed(store: SettingsStore, state: File, now: Long): Map<String, Pair<Any?, Long>> {
        val saved = runCatching { JSONObject(state.readText()) }.getOrDefault(JSONObject())
        return store.snapshot().filter { (k, v) -> name(k) != null && !(k in SECRETS && (v as? String).isNullOrBlank()) }.mapValues { (k, v) ->
            val was = saved.optJSONObject(name(k)!!)
            v to (was?.takeIf { it.opt("v")?.toString() == kumahub.setup.SetupCopy.encode(v).toString() }?.optLong("t") ?: now)
        }
    }

    @Synchronized
    fun outgoing(store: SettingsStore, state: File, device: String, now: Long): JSONObject =
        sync(state, device, now).outgoing(keepSecrets(store.snapshot(), state))

    private fun keepSecrets(all: Map<String, Any?>, state: File): Map<String, Any?> {
        val blank = SECRETS.filter { (all[it] as? String).isNullOrBlank() }
        if (blank.isEmpty()) return all
        val saved = runCatching { JSONObject(state.readText()) }.getOrDefault(JSONObject())
        return all - blank.toSet() + blank.mapNotNull { k -> (saved.optJSONObject(name(k)!!)?.opt("v") as? String)?.let { k to it } }
    }

    @Synchronized
    fun incoming(store: SettingsStore, state: File, theirs: JSONObject?, beforeCommit: (Map<String, Any?>) -> Unit): Set<String> {
        val all = store.snapshot()
        return sync(state).incoming(theirs, all) { changes ->
            val batch = changes.mapValues { (key, value) ->
                when {
                    value == null -> null
                    value is Boolean && (all[key] == null || all[key] is Boolean) -> value
                    value is String && (all[key] == null || all[key] is String) -> value
                    value is Number && (all[key] == null || all[key] is Int) -> value.toInt()
                    value is List<*> && (all[key] == null || all[key] is Collection<*>) -> value.map { it.toString() }.toSet()
                    else -> throw IOException("Unsupported preference type for $key")
                }
            }
            beforeCommit(batch)
            if (!store.commit(batch)) throw IOException("Could not commit synced settings")
            emptySet()
        }
    }
}
