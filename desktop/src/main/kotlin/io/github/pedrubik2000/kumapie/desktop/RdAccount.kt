package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class RdAuth(private val base: String = "https://api.real-debrid.com", private val client: String = OPEN_SOURCE_CLIENT) {
    class Device(val code: String, val user: String, val url: String, val interval: Int, val expiresIn: Int)
    class Tokens(val access: String, val refresh: String, val clientId: String, val secret: String, val expiresAt: Long)
    class Failed(message: String) : Exception(message)

    private fun call(method: String, path: String, form: Map<String, String> = emptyMap()): Pair<Int, JSONObject?> {
        val body = form.entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }
        val c = URL(base + path + if (method == "GET" && body.isNotEmpty()) "?$body" else "").openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = 15_000
        if (method == "POST") { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
        return code to runCatching { JSONObject(text) }.getOrNull()
    }

    suspend fun start(): Device = withContext(Dispatchers.IO) {
        val (code, j) = call("GET", "/oauth/v2/device/code", mapOf("client_id" to client, "new_credentials" to "yes"))
        if (code != 200 || j == null) throw Failed("Real-Debrid did not answer ($code)")
        Device(j.getString("device_code"), j.getString("user_code"), j.optString("direct_verification_url").ifEmpty { j.getString("verification_url") },
            j.optInt("interval", 5), j.optInt("expires_in", 600))
    }

    suspend fun waitFor(d: Device, now: () -> Long = System::currentTimeMillis, pause: suspend (Long) -> Unit = { delay(it) }): Tokens {
        val until = now() + d.expiresIn * 1000L
        while (now() < until) {
            pause(d.interval * 1000L)
            val (code, j) = withContext(Dispatchers.IO) { call("GET", "/oauth/v2/device/credentials", mapOf("client_id" to client, "code" to d.code)) }
            if (code == 200 && j?.has("client_secret") == true) return token(j.getString("client_id"), j.getString("client_secret"), d.code, now)
        }
        throw Failed("The code expired. Try again.")
    }

    suspend fun renew(t: Tokens, now: () -> Long = System::currentTimeMillis): Tokens = token(t.clientId, t.secret, t.refresh, now)

    private suspend fun token(id: String, secret: String, code: String, now: () -> Long): Tokens = withContext(Dispatchers.IO) {
        val (status, j) = call("POST", "/oauth/v2/token", mapOf("client_id" to id, "client_secret" to secret, "code" to code, "grant_type" to GRANT))
        if (status != 200 || j == null || !j.has("access_token")) throw Failed("Real-Debrid refused the login ($status)")
        Tokens(j.getString("access_token"), j.getString("refresh_token"), id, secret, now() + j.optLong("expires_in", 3600) * 1000)
    }

    companion object {
        const val OPEN_SOURCE_CLIENT = "X245A4XAIBGVM"
        const val GRANT = "http://oauth.net/grant_type/device/1.0"
    }
}

object RdAccount {
    private const val ID = "rd_client_id"
    private const val SECRET = "rd_client_secret"
    private const val REFRESH = "rd_refresh"
    private const val EXPIRES = "rd_expires_at"
    private const val EARLY = 10 * 60_000L

    fun renewable(settings: Settings) = settings.prefs.getString(REFRESH, "").orEmpty().isNotEmpty()

    fun store(settings: Settings, t: RdAuth.Tokens) {
        val a = settings.addons
        settings.prefs.edit().putString(ID, t.clientId).putString(SECRET, t.secret).putString(REFRESH, t.refresh).putLong(EXPIRES, t.expiresAt).apply()
        settings.setSources(kitsu = Addons.KITSU in a, english = Addons.OPENSUBTITLES in a, rd = t.access)
    }

    fun logOut(settings: Settings) {
        settings.prefs.edit().remove(ID).remove(SECRET).remove(REFRESH).remove(EXPIRES).apply()
        settings.rdToken = ""
        settings.addons = settings.addons.filterNot { "realdebrid=" in it }
        if (settings.torrents) settings.streamTorrents(true)
    }

    suspend fun renewIfDue(settings: Settings, auth: RdAuth = RdAuth(), now: () -> Long = System::currentTimeMillis): Boolean {
        val p = settings.prefs
        val refresh = p.getString(REFRESH, "").orEmpty()
        if (refresh.isEmpty() || p.getLong(EXPIRES, 0) - now() > EARLY) return false
        val t = auth.renew(RdAuth.Tokens(settings.rdToken, refresh, p.getString(ID, "").orEmpty(), p.getString(SECRET, "").orEmpty(), 0), now)
        store(settings, t)
        return true
    }

    suspend fun keepFresh(settings: Settings) {
        while (true) {
            runCatching { renewIfDue(settings) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            delay(5 * 60_000L)
        }
    }
}
