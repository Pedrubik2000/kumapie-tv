package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kumahub.setup.SiblingPull
import kumahub.srs.hub.HubServer
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object SettingsPull {
    private const val SECRETS = "sibling_pull_secrets"
    private val pulls = ConcurrentHashMap<String, SiblingPull>()

    private fun secrets(prefs: SharedPreferences) = runCatching { JSONObject(prefs.getString(SECRETS, "{}").orEmpty()) }.getOrDefault(JSONObject())

    fun keep(prefs: SharedPreferences, sibling: String, secret: String) {
        prefs.edit().putString(SECRETS, secrets(prefs).put(sibling, secret).toString()).commit()
    }

    fun answer(prefs: SharedPreferences, state: File, pulled: File, device: String, sibling: String, sig: String?, body: ByteArray, now: Long = System.currentTimeMillis()): HubServer.Reply {
        val secret = secrets(prefs).optString(sibling).takeIf { it.isNotEmpty() }
        val pull = pulls.getOrPut(pulled.canonicalPath) { SiblingPull({ device }, pulled) }
        return pull.answer(sibling, listOfNotNull(secret), sig, body, SettingsSync.timed(prefs, state, device, now), SettingsSync::name)
    }
}
