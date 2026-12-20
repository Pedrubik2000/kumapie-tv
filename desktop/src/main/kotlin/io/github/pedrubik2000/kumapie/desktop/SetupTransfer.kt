package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.SetupParts
import kumahub.setup.SetupCopy
import kumahub.srs.PeerSync
import org.json.JSONObject

internal class SetupTransfer(private val hub: String, private val device: String) {
    private val secret = PeerSync.newSecret()
    private val keys = SetupCopy.ephemeral()
    private val pub = SetupCopy.pub(keys)
    private val request = JSONObject().put("device", device).put("secret", secret).put("pub", pub).toString().toByteArray()

    fun poll(adopt: (String, String, String, String?) -> Unit): PeerSync.PairState {
        val connection = PeerSync.open(hub, "/pair", device, secret, request)
        try {
            val status = connection.responseCode
            if (status != 200 && status != 202) {
                val reason = connection.errorStream?.use { String(it.readNBytes(1024)) }
                return PeerSync.PairState.Failed(reason?.ifBlank { null } ?: tr("Pairing did not finish"))
            }
            val reply = JSONObject(connection.inputStream.use { String(it.readNBytes(8192)) })
            if (status == 202) return PeerSync.PairState.Waiting(PeerSync.code(secret, if (reply.optBoolean("setup")) pub else ""))
            val got = SetupCopy.fetch(hub, device, secret, keys)
            if (got is SetupCopy.Got.Failed) return PeerSync.PairState.Failed(tr(got.message))
            val name = reply.optString("device", "kumapie")
            adopt(hub, secret, name, reply.optString("app").ifEmpty { null })
            if (got is SetupCopy.Got.Ok) copySetup(Settings(Context()).prefs, got.bundle)
            return PeerSync.PairState.Paired(name)
        } finally {
            connection.disconnect()
        }
    }
}

internal fun copySetup(prefs: SharedPreferences, bundle: SetupCopy.Bundle) {
    val edit = prefs.edit()
    val parts = bundle.parts.filter { (name, values) ->
        val accepts = SetupParts.rules[name] ?: return@filter false
        values.filterKeys(accepts).values.all { v -> v is String || v is Boolean || (v is List<*> && v.all { it is String }) }
    }
    parts["anilist"]?.takeIf { !(it["anilist_token"] as? String).isNullOrBlank() }?.let {
        if (!(it["anilist_viewer"] as? String).orEmpty().equals(prefs.getString("anilist_viewer", ""), ignoreCase = true)) {
            AniListSync.forget(prefs, edit, save = false)
            edit.remove("desktop_anilist_refreshed")
        }
        edit.putBoolean("anilist_logged_out", false)
    }
    SetupCopy.copy(bundle, parts.keys, { group, key, _ -> SetupParts.rules.getValue(group)(key) }) { key, value ->
        when (value) {
            is Boolean -> edit.putBoolean(key, value)
            is String -> edit.putString(key, value)
            is List<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
    edit.commit()
    Onboarding.markCopied(prefs, Onboarding.stepsOf(parts.keys))
}
