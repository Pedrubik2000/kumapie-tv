package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import io.github.pedrubik2000.kumapie.settings.SettingsPersistence
import kumahub.srs.ReviewLimits
import org.json.JSONObject
import java.io.File

object SettingsSync {
    const val PART = SettingsPersistence.PART
    const val NEW_PER_DAY = SettingsPersistence.NEW_PER_DAY
    const val MAX_PER_DAY = SettingsPersistence.MAX_PER_DAY
    const val NEW_ORDER = SettingsPersistence.NEW_ORDER

    private val persistence = SettingsPersistence(
        setOf(AudioSources.KEY, HomeSort.WATCHING_KEY, HomeSort.PLANNING_KEY),
        listOf(DictFollow.REMOVED, ContinueHidden.PREFIX, JimakuRelease.ALWAYS, JimakuRelease.ENTRY),
    )

    fun name(key: String) = persistence.name(key)
    fun key(name: String) = persistence.key(name)

    fun limits(prefs: SharedPreferences): ReviewLimits = ReviewLimits.from { n -> key(n)?.let { prefs.all[it]?.toString() } }

    fun timed(prefs: SharedPreferences, state: File, now: Long) = persistence.timed(prefs.settingsStore(), state, now)

    private val taken = java.util.concurrent.ConcurrentHashMap<String, () -> Boolean>()

    fun took(key: String): Boolean = taken.remove(key)?.invoke() == true

    fun pending(prefs: SharedPreferences, state: File, key: String): Boolean {
        val name = name(key) ?: return false
        val was = runCatching { JSONObject(state.readText()) }.getOrNull()?.optJSONObject(name)?.opt("v")?.takeIf { it != JSONObject.NULL }
        val v = prefs.all[key] ?: return was != null
        return was?.toString() != kumahub.setup.SetupCopy.encode(v).toString()
    }

    fun outgoing(prefs: SharedPreferences, state: File, device: String, now: Long): JSONObject =
        persistence.outgoing(prefs.settingsStore(), state, device, now).also(HdSync::outgoing)

    @Synchronized
    fun incoming(prefs: SharedPreferences, state: File, theirs: JSONObject?): Set<String> {
        HdSync.incoming(theirs)
        var marked = emptySet<String>()
        var saved = false
        try {
            val changed = persistence.incoming(prefs.settingsStore(), state, theirs) { batch ->
                marked = batch.keys
                for ((key, value) in batch) taken[key] = { prefs.all[key] == value }
            }
            saved = true
            return changed
        } finally {
            if (!saved) marked.forEach { taken.remove(it) }
        }
    }
}
