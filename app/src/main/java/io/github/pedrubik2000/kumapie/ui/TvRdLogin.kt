package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal class RdAuth(private val base: String = "https://api.real-debrid.com", private val client: String = OPEN_SOURCE_CLIENT) {
    class Device(val code: String, val user: String, val url: String, val interval: Int, val expiresIn: Int)
    class Tokens(val access: String, val refresh: String, val clientId: String, val secret: String, val expiresAt: Long)
    class Failed(message: String, val refused: Boolean = false) : Exception(message)

    private fun call(method: String, path: String, form: Map<String, String> = emptyMap()): Pair<Int, JSONObject?> {
        val body = form.entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }
        try {
            val c = URL(base + path + if (method == "GET" && body.isNotEmpty()) "?$body" else "").openConnection() as HttpURLConnection
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = 15_000
            if (method == "POST") { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            return code to runCatching { JSONObject(text) }.getOrNull()
        } catch (e: java.io.IOException) { throw Failed(tr("Could not reach Real-Debrid. Check your connection and try again.")) }
    }

    suspend fun start(): Device = withContext(Dispatchers.IO) {
        val (code, j) = call("GET", "/oauth/v2/device/code", mapOf("client_id" to client, "new_credentials" to "yes"))
        if (code != 200 || j == null) throw Failed(tr("Real-Debrid did not answer (%d)", code))
        Device(j.getString("device_code"), j.getString("user_code"), j.optString("direct_verification_url").ifEmpty { j.getString("verification_url") },
            j.optInt("interval", 5), j.optInt("expires_in", 600))
    }

    suspend fun waitFor(d: Device, now: () -> Long = System::currentTimeMillis, pause: suspend (Long) -> Unit = { delay(it) }): Tokens {
        val until = now() + d.expiresIn * 1000L
        while (now() < until) {
            pause(d.interval * 1000L)
            val (code, j) = try { withContext(Dispatchers.IO) { call("GET", "/oauth/v2/device/credentials", mapOf("client_id" to client, "code" to d.code)) } } catch (e: Failed) { continue }
            if (code == 200 && j?.has("client_secret") == true) return token(j.getString("client_id"), j.getString("client_secret"), d.code, now)
            val pending = code == 403 && j?.optString("error") == PENDING
            if (!pending && !transient(code)) throw Failed(tr("Real-Debrid stopped the login (%s). Try again.", j?.optString("error").orEmpty().ifEmpty { tr("error %d", code) }))
        }
        throw Failed(tr("The code expired. Try again."))
    }

    suspend fun renew(t: Tokens, now: () -> Long = System::currentTimeMillis): Tokens = token(t.clientId, t.secret, t.refresh, now)

    private suspend fun token(id: String, secret: String, code: String, now: () -> Long): Tokens = withContext(Dispatchers.IO) {
        val (status, j) = call("POST", "/oauth/v2/token", mapOf("client_id" to id, "client_secret" to secret, "code" to code, "grant_type" to GRANT))
        if (status != 200 || j == null || !j.has("access_token")) throw Failed(tr("Real-Debrid refused the login (%d)", status), refused = status in 400..499 && !transient(status))
        Tokens(j.getString("access_token"), j.getString("refresh_token"), id, secret, now() + j.optLong("expires_in", 3600) * 1000)
    }

    private fun transient(status: Int) = status >= 500 || status == 408 || status == 429

    companion object {
        const val OPEN_SOURCE_CLIENT = "X245A4XAIBGVM"
        const val PENDING = "authorization_pending"
        const val GRANT = "http://oauth.net/grant_type/device/1.0"
    }
}

internal object RdAccount {
    private const val ID = "rd_client_id"
    private const val SECRET = "rd_client_secret"
    private const val REFRESH = "rd_refresh"
    private const val EXPIRES = "rd_expires_at"
    private const val OURS = "rd_ours"
    private const val EARLY = 10 * 60_000L
    private val TOKEN = Regex("realdebrid=[^/|%]+")

    fun ours(s: Settings) = s.rdToken.isNotEmpty() && s.prefs.getString(REFRESH, "").orEmpty().isNotEmpty() && s.prefs.getString(OURS, "") == s.rdToken

    fun store(settings: Settings, t: RdAuth.Tokens) {
        val old = settings.addons
        val addons = if (old.any { "realdebrid=" in it }) old.map { TOKEN.replace(it, "realdebrid=${t.access}") }
        else old.filterNot { it == Addons.TORRENTIO_PLAIN } + Addons.torrentio(t.access)
        settings.prefs.edit().putString(ID, t.clientId).putString(SECRET, t.secret).putString(REFRESH, t.refresh).putLong(EXPIRES, t.expiresAt)
            .putString(OURS, t.access).apply()
        settings.rdToken = t.access
        settings.addons = addons
    }

    private fun forget(settings: Settings) = settings.prefs.edit().remove(ID).remove(SECRET).remove(REFRESH).remove(EXPIRES).remove(OURS).apply()

    suspend fun renewIfDue(settings: Settings, auth: RdAuth = RdAuth(), now: () -> Long = System::currentTimeMillis): Boolean {
        val p = settings.prefs
        val refresh = p.getString(REFRESH, "").orEmpty()
        if (refresh.isEmpty()) return false
        if (!ours(settings)) { forget(settings); return false }
        if (p.getLong(EXPIRES, 0) - now() > EARLY) return false
        val t = try {
            auth.renew(RdAuth.Tokens(settings.rdToken, refresh, p.getString(ID, "").orEmpty(), p.getString(SECRET, "").orEmpty(), 0), now)
        } catch (e: RdAuth.Failed) {
            if (!e.refused) throw e
            forget(settings)
            return false
        }
        if (!ours(settings)) { forget(settings); return false }
        store(settings, t)
        return true
    }

    suspend fun keepFresh(settings: Settings) {
        while (true) {
            runCatching { renewIfDue(settings) }.onFailure { if (it is CancellationException) throw it }
            delay(5 * 60_000L)
        }
    }
}

@Composable
internal fun RdLoginRow(settings: Settings, modifier: Modifier = Modifier, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var device by remember { mutableStateOf<RdAuth.Device?>(null) }
    var said by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var logged by remember { mutableStateOf(RdAccount.ours(settings)) }
    if (logged) return SetRow("Real-Debrid", tr("Logged in: videos come from Real-Debrid"), modifier) { SetPill(tr("Logged in"), it) }
    ActionRow(tr("Log in with Real-Debrid"), tr("Shows a code to type at real-debrid.com/device, on your phone or computer"),
        if (device != null) tr("Waiting…") else tr("Log in"), modifier) {
        if (job?.isActive == true) return@ActionRow
        said = ""
        job = scope.launch {
            val auth = RdAuth()
            runCatching { auth.start().also { device = it }.let { auth.waitFor(it) } }
                .onSuccess { RdAccount.store(settings, it); logged = true; device = null; onSaved() }
                .onFailure { if (it is CancellationException) throw it; device = null; said = it.message.orEmpty() }
        }
    }
    device?.let {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(tr("Go to %1\$s and type", it.url.substringAfter("//").substringBefore('?')) + "  ", color = Colors.text, fontSize = 18.sp)
            Text(it.user, color = Colors.accent, fontSize = 22.sp)
        }
    }
    if (said.isNotEmpty()) SetStatus(said)
}
