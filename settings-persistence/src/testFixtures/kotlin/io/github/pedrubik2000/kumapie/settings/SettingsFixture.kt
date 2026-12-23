package io.github.pedrubik2000.kumapie.settings

import org.json.JSONArray
import org.json.JSONObject

object SettingsFixture {
    val initial = mapOf("seek_step" to 5, "slow" to true, "learning" to setOf("ja"), "server" to "local")
    val expected = mapOf("seek_step" to 10, "learning" to setOf("en", "ja"), "server" to "local", "ui_lang" to "es", "plain_words" to true)
    val changed = setOf("seek_step", "slow", "learning", "ui_lang", "plain_words")

    fun remote() = JSONObject().apply {
        fun entry(v: Any) = JSONObject().put("v", v).put("t", 42).put("by", "remote")
        put("kumapie.seek_step", entry(10))
        put("kumapie.slow", entry(JSONObject.NULL))
        put("kumapie.learning", entry(JSONArray(listOf("en", "ja"))))
        put("kumapie.ui_lang", entry("es"))
        put("kumapie.plain_words", entry(true))
        put("kumapie.server", entry("foreign"))
    }
}
