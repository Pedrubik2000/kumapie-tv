package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import kumahub.srs.CardWire
import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Base64

object HubAnki {
    const val ROUTE = "/cards/anki"
    const val KEY = "cards_to"
    const val COPIED = "tv_cards_copied_to_anki"
    private const val MAX_BODY = HubServer.MAX_BODY

    fun wanted(prefs: SharedPreferences): Boolean = prefs.getString(KEY, null) == "anki"

    fun choose(prefs: SharedPreferences, anki: Boolean) { prefs.edit().putString(KEY, if (anki) "anki" else "kumapie").apply() }

    fun add(server: HubServer, add: (Map<String, String>, String, File) -> Unit) {
        server.route(ROUTE, MAX_BODY) { call ->
            val o = JSONObject(String(call.body, Charsets.UTF_8))
            val fields = o.getJSONObject("fields").let { f -> f.keys().asSequence().associateWith(f::getString) }
            val dir = java.nio.file.Files.createTempDirectory("tvcard").toFile()
            try {
                o.optJSONObject("files")?.let { files -> files.keys().asSequence().filter(CardWire::safe).forEach { File(dir, it).writeBytes(Base64.getDecoder().decode(files.getString(it))) } }
                val result = runCatching { add(fields, o.optString("tags"), dir) }.exceptionOrNull()
                when {
                    result == null -> HubServer.Reply(200, "{}".toByteArray())
                    result.message.orEmpty().contains("duplicate", ignoreCase = true) -> HubServer.Reply(200, """{"duplicate":true}""".toByteArray())
                    else -> HubServer.Reply(502, (result.message ?: result.toString()).toByteArray())
                }
            } finally { dir.deleteRecursively() }
        }
    }

    fun send(address: String, me: String, secret: String, fields: Map<String, String>, tags: String, media: File): Result<Boolean> = runCatching {
        val files = JSONObject()
        CardWire.media(JSONObject(fields).toString()).forEach { n ->
            File(media, n).takeIf { it.isFile }?.let { files.put(n, Base64.getEncoder().encodeToString(it.readBytes())) }
        }
        val body = JSONObject().put("fields", JSONObject(fields)).put("tags", tags).put("files", files).toString().toByteArray()
        val c = PeerSync.open(address, ROUTE, me, secret, body)
        try {
            val text = (if (c.responseCode == 200) c.inputStream else c.errorStream)?.use { String(it.readBytes()) }.orEmpty()
            if (c.responseCode != 200) throw IOException(text.ifEmpty { "the main device answered ${c.responseCode}" })
            !JSONObject(text).optBoolean("duplicate")
        } finally { c.disconnect() }
    }

    class Copied(val sent: Int, val skipped: Int, val failed: Int, val first: String?)

    fun copyAll(cards: List<Pair<Map<String, String>, String>>, send: (Map<String, String>, String) -> Result<Boolean>): Copied {
        var sent = 0
        var skipped = 0
        var failed = 0
        var first: String? = null
        for ((fields, tags) in cards) {
            val r = send(fields, tags)
            if (r.isFailure) { failed++; first = first ?: r.exceptionOrNull()?.message; if (failed >= 3 && sent + skipped == 0) break }
            else if (r.getOrThrow()) sent++ else skipped++
        }
        return Copied(sent, skipped, failed, first)
    }
}
