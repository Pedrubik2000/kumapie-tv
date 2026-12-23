package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.settings.SettingsStore

internal fun SharedPreferences.settingsStore(): SettingsStore = AndroidSettingsStore(this)

private class AndroidSettingsStore(private val prefs: SharedPreferences) : SettingsStore {
    override fun snapshot(): Map<String, Any?> = prefs.all

    override fun commit(changes: Map<String, Any?>): Boolean {
        val before = snapshot()
        var saved = false
        try {
            saved = write(changes)
            return saved
        } finally {
            if (!saved) {
                val current = snapshot()
                val restore = changes.keys.filter { current[it] == changes[it] && current[it] != before[it] }
                if (restore.isNotEmpty()) write(restore.associateWith { before[it] })
            }
        }
    }

    private fun write(values: Map<String, Any?>): Boolean {
        val edit = prefs.edit()
        for ((key, value) in values) when (value) {
            null -> edit.remove(key)
            is Boolean -> edit.putBoolean(key, value)
            is String -> edit.putString(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is Float -> edit.putFloat(key, value)
            is Set<*> -> edit.putStringSet(key, value.map { it.toString() }.toSet())
            else -> error("Unsupported preference type for $key")
        }
        return edit.commit()
    }
}
