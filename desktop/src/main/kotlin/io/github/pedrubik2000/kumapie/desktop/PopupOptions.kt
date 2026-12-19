package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AudioSources
import io.github.pedrubik2000.kumapie.lang.FastAudio
import io.github.pedrubik2000.kumapie.lang.HdSync
import kumahub.srs.PeerSync
import org.json.JSONArray
import org.json.JSONObject

internal fun popupProfile(file: JSONObject?) = file?.optJSONObject(HdSync.ACTIVE)?.optString("v")?.ifBlank { null } ?: "ja"

internal fun popupChange(file: JSONObject, name: String, now: Long, value: (Any?) -> Any): JSONObject {
    val profile = popupProfile(file)
    val key = "hd.p.$profile.$name"
    val old = file.optJSONObject(key)
    val stamp = maxOf(now, (old?.optLong("t") ?: 0L) + 1)
    val entry = JSONObject().put("v", value(old?.opt("v"))).put("t", stamp).put("by", "kumapie")
    return JSONObject().put(key, entry)
}

internal fun hubAudio(expression: String, reading: String, all: Boolean): List<AudioSources.Candidate> {
    val peer = PcSync.peer
    val secret = PcSync.prefsForHub.get(PeerSync.SECRET) ?: return emptyList()
    if (!peer.paired() || peer.hub().startsWith("127.0.0.1:")) return emptyList()
    return if (all) AudioSources.hubCandidates(peer.hub(), peer.deviceName(), secret, expression, reading)
    else AudioSources.hubBest(peer.hub(), peer.deviceName(), secret, expression, reading)
}

internal fun usesAppAudio(sources: JSONArray?): Boolean {
    if (sources == null) return true
    if ((0 until sources.length()).any { sources.optJSONObject(it)?.optString("id") == "kumapie-jpod" }) return true
    val only = sources.takeIf { it.length() == 1 }?.optJSONObject(0)
    return only?.optString("id") == "default-tts" && only.optBoolean("enabled", true)
}

internal fun Hd.updateAudio(order: String) {
    updatePopup("audioSources") { old ->
        val prefs = Settings(Japanese.context).prefs
        val port = if (AudioSources.PACK in AudioSources.on(order)) AudioSources.serve(FastAudio.dir(Japanese.context)) {
            AudioSources.PACK in AudioSources.on(prefs.getString(AudioSources.KEY, null))
        } else null
        popupSources(order, old as? JSONArray, port)
    }
}

internal fun popupSources(order: String, previous: JSONArray?, port: Int?): JSONArray {
    val existing = List(previous?.length() ?: 0) { previous?.optJSONObject(it) }.filterNotNull()
    val sources = AudioSources.rows(order).mapNotNull { (id, on) ->
        when (id) {
            AudioSources.PACK -> source("app-word-audio", "custom-json", on && port != null,
                "http://127.0.0.1:${port ?: AudioSources.PORT}/?term={term}&reading={reading}")
            AudioSources.JPOD -> source("kumapie-jpod", "custom", on,
                "https://assets.languagepod101.com/dictionary/japanese/audiomp3.php?kanji={term}&kana={reading}")
            AudioSources.VOICEVOX -> {
                val voice = existing.firstOrNull { it.optString("id") == "default-tts" }
                voice?.let { JSONObject(it.toString()).put("enabled", on) } ?: source("default-tts", "text-to-speech-reading", on, "")
            }
            else -> null
        }
    }
    val managed = sources.map { it.getString("id") }
    return JSONArray(sources + existing.filterNot { it.optString("id") in managed })
}

private fun source(id: String, type: String, enabled: Boolean, url: String) =
    JSONObject().put("id", id).put("type", type).put("enabled", enabled).put("url", url).put("voice", "")
