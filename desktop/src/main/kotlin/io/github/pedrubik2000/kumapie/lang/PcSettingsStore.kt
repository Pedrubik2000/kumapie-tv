package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.settings.SettingsStore

internal fun SharedPreferences.settingsStore(): SettingsStore = this
