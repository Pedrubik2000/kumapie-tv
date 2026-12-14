package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val LOG_OUT_ALL get() = tr("Log out on all your devices")

internal fun browse(url: String) { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } }

internal fun aniListToken(pasted: String) = AniList.tokenOf(pasted.trim()) ?: pasted.trim().takeIf { it.isNotEmpty() && ' ' !in it && '#' !in it }

@Composable
private fun Panel(bare: Boolean = false, content: @Composable () -> Unit) =
    Column(if (bare) Modifier else Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

@Composable
internal fun AniListRows(settings: Settings, onChange: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(settings.anilist.takeIf { settings.anilistToken.isNotEmpty() }) }
    var pasted by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    if (user != null) {
        Choice("AniList", tr("Progress and scores you set here go to your list"), if (user.isNullOrEmpty()) tr("Logged in") else tr("Logged in as %s", user), null)
        Row(Modifier.padding(top = 3.dp)) { Button(LOG_OUT_ALL) { settings.logOutAniList(); user = null; said = null; onChange() } }
        return
    }
    Panel {
        Line(tr("Log in so your progress and scores are saved to your AniList."), Look.body.copy(fontSize = 15.sp), maxLines = 2)
        Line(tr("1. Press the button and allow kumapie in your browser. 2. Copy the code AniList shows. 3. Paste it below."), Look.body.copy(color = Look.muted, fontSize = 12.sp), maxLines = 3)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(tr("Log in with AniList"), primary = true) { browse(AniList.loginUrl(AniList.TV_CLIENT)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(pasted, { pasted = it; said = null }, Modifier.widthIn(min = 360.dp, max = 480.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = Look.mono.copy(color = Look.ink, fontSize = 13.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
                decorationBox = { inner -> androidx.compose.foundation.layout.Box { if (pasted.isEmpty()) Line(tr("Paste the AniList code here"), Look.mono.copy(fontSize = 13.sp)); inner() } })
            Button(if (busy) tr("Checking…") else tr("Connect")) {
                val token = aniListToken(pasted)
                if (busy) return@Button
                if (token == null) { said = tr("That does not look like the code AniList shows."); return@Button }
                busy = true
                scope.launch {
                    runCatching { settings.logInAniList(token) }
                        .onSuccess { user = it; pasted = ""; onChange() }
                        .onFailure { if (it is CancellationException) throw it; said = tr("AniList did not accept that code. Copy it again, whole.") }
                    busy = false
                }
            }
        }
        said?.let { Line(it, Look.mono.copy(color = Colors.unknown, fontSize = 12.sp), maxLines = 2) }
    }
}

@Composable
internal fun JimakuRows(settings: Settings, primary: Boolean = true, onChange: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(settings.jimakuKey.isNotEmpty()) }
    var pasted by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    if (saved) {
        Choice(tr("Jimaku key"), tr("Japanese lines for streamed episodes come from jimaku.cc"), tr("Saved"), null)
        Row(Modifier.padding(top = 3.dp)) { Button(tr("Change key")) { saved = false; said = null } }
        return
    }
    Panel {
        Line(tr("Jimaku gives kumapie the Japanese lines you tap to look up words. The key is free."), Look.body.copy(fontSize = 15.sp), maxLines = 2)
        Line(tr("1. Make a free account on jimaku.cc. 2. Open Account and copy your API key. 3. Paste it below."), Look.body.copy(color = Look.muted, fontSize = 12.sp), maxLines = 3)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(tr("Open jimaku.cc"), primary = primary) { browse(JIMAKU_ACCOUNT) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(pasted, { pasted = it; said = null }, Modifier.widthIn(min = 360.dp, max = 480.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = Look.mono.copy(color = Look.ink, fontSize = 13.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
                decorationBox = { inner -> androidx.compose.foundation.layout.Box { if (pasted.isEmpty()) Line(tr("Paste your Jimaku key"), Look.mono.copy(fontSize = 13.sp)); inner() } })
            Button(if (busy) tr("Checking…") else tr("Save")) {
                val key = pasted.trim()
                if (busy) return@Button
                if (key.isEmpty() || ' ' in key) { said = tr("That does not look like a Jimaku key. Copy it again from Account."); return@Button }
                busy = true
                scope.launch {
                    if (jimakuRefuses(key)) said = tr("Jimaku did not accept that key. Copy it again from Account, whole.")
                    else { settings.jimakuKey = key; pasted = ""; saved = true; onChange() }
                    busy = false
                }
            }
        }
        said?.let { Line(it, Look.mono.copy(color = Colors.unknown, fontSize = 12.sp), maxLines = 2) }
    }
}

private const val JIMAKU_ACCOUNT = "https://jimaku.cc/account"

private suspend fun jimakuRefuses(key: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val c = URI("https://jimaku.cc/api/entries/search?query=a").toURL().openConnection() as HttpURLConnection
        c.setRequestProperty("Authorization", key)
        c.setRequestProperty("User-Agent", "kumapie (github.com/Pedrubik2000/kumapie-tv)")
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { c.responseCode in setOf(401, 403) } finally { c.disconnect() }
    }.getOrDefault(false)
}

@Composable
internal fun RdRows(settings: Settings, tile: Boolean = false, showing: RdAuth.Device? = null, onState: (RdAccount.State) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(RdAccount.state(settings)) }
    var device by remember { mutableStateOf(showing) }
    var said by remember { mutableStateOf<String?>(RdAccount.ENDED_TEXT.takeIf { RdAccount.ended(settings) }) }
    var job by remember { mutableStateOf<Job?>(null) }
    if (state != RdAccount.State.OUT) {
        if (tile) Line(tr("Logged in"), Look.mono.copy(color = Look.ink, fontSize = 13.sp))
        else if (state == RdAccount.State.OURS) Choice("Real-Debrid", tr("While you are logged in, videos come from Real-Debrid instead of torrents."), tr("Logged in"), null)
        else Choice("Real-Debrid", tr("kumapie uses that key as it is."), tr("Logged in (Real-Debrid key from your other devices)"), null)
        Row(Modifier.padding(top = 3.dp)) { Button(LOG_OUT_ALL) { RdAccount.logOut(settings); state = RdAccount.State.OUT; said = null; onState(state) } }
        return
    }
    Panel(tile) {
        if (!tile) Line(tr("Optional. Without Real-Debrid, kumapie plays through torrents. While you are logged in, videos come from Real-Debrid instead of torrents."), Look.body.copy(fontSize = 15.sp), maxLines = 3)
        val d = device
        if (d == null) {
            Button(tr("Log in with Real-Debrid"), primary = true) {
                said = null
                job = scope.launch {
                    val auth = RdAuth()
                    runCatching { auth.start().also { device = it; browse(it.url) }.let { auth.waitFor(it) } }
                        .onSuccess { RdAccount.store(settings, it); state = RdAccount.State.OURS; onState(state) }
                        .onFailure { if (it is CancellationException) throw it; said = it.message ?: "$it" }
                    device = null
                }
            }
        } else {
            Line(tr("Your code"), Look.body.copy(color = Look.muted, fontSize = 12.sp))
            Line(d.user, Look.mono.copy(color = Look.accent, fontSize = 28.sp))
            Line(tr("Enter it on the Real-Debrid page that just opened. kumapie continues by itself."), Look.body.copy(color = Look.muted, fontSize = 12.sp), maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(tr("Open the page again")) { browse(d.url) }
                Button(tr("Cancel")) { job?.cancel(); device = null }
            }
        }
        said?.let { Line(it, Look.mono.copy(color = Colors.unknown, fontSize = 12.sp), maxLines = 2) }
    }
}
