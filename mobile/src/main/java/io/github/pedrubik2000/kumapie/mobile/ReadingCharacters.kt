package io.github.pedrubik2000.kumapie.mobile

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object ReadingCharacters {
    private const val WORKS = "reading_works"
    private const val FETCHED = "reading_characters_fetched"
    private val seen = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    fun note(context: Context, work: String?) {
        val w = work?.trim().orEmpty()
        if (w.isEmpty() || !seen.add(w)) return
        val prefs = Settings(context).prefs
        val all = prefs.getStringSet(WORKS, emptySet()).orEmpty()
        if (w !in all) prefs.edit().putStringSet(WORKS, all + w).apply()
    }

    fun sync(context: Context, settings: Settings) = runCatching {
        if (settings.server.isEmpty()) return@runCatching
        val works = settings.prefs.getStringSet(WORKS, emptySet()).orEmpty()
        if (works.isNotEmpty()) post("${settings.server}/api/characters/works", JSONObject().put("works", JSONArray(works.toList())).toString())
        val yomitan = YomitanDictionaries.get(context)
        val newest = yomitan.pcJapanese(settings.server).filter { it.startsWith("bee_reading_") }.maxOrNull() ?: return@runCatching
        if (newest == settings.prefs.getString(FETCHED, null)) return@runCatching
        kotlinx.coroutines.runBlocking {
            yomitan.importFromPc(settings.server, newest).forEach { Log.i("kumapie", "reading characters: $it") }
        }
        WordColours.forgetFaces()
        settings.prefs.edit().putString(FETCHED, newest).apply()
    }.onFailure { Log.w("kumapie", "reading characters: $it") }

    private fun post(url: String, body: String) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 60_000; c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        try { c.outputStream.use { it.write(body.toByteArray()) }; c.responseCode } finally { c.disconnect() }
    }
}
