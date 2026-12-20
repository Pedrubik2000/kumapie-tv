package io.github.pedrubik2000.kumapie.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.i18n.Tr
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.LivePairing
import io.github.pedrubik2000.kumapie.lang.Pairing

@Composable
internal fun TvOnboarding(settings: Settings, again: Boolean = false, atReady: SettingsCat? = null, onSettings: (SettingsCat) -> Unit = {}, onDone: () -> Unit) =
    TvOnboarding(settings, LivePairing(LocalContext.current.applicationContext), onDone, again, onSettings, atReady)

@Composable
internal fun TvOnboarding(settings: Settings, pairing: Pairing, onDone: () -> Unit, again: Boolean = false, onSettings: (SettingsCat) -> Unit = {}, atReady: SettingsCat? = null) {
    val prefs = settings.prefs
    var changed by remember { mutableIntStateOf(0) }
    remember { if (again || atReady != null) prefs.edit().putStringSet(Onboarding.DONE, Onboarding.STEPS.toSet()).apply() }
    var step by remember { mutableStateOf(if (again) Onboarding.SYNC else Onboarding.next(Onboarding.done(prefs), true) ?: Onboarding.DEVICE) }
    var ready by remember { mutableStateOf(atReady != null) }
    var lang by remember { mutableStateOf(settings.menuLanguage) }
    remember(lang) { Tr.use(lang) }
    val nav = remember { StepNav(settings, { step }, { step = it; changed++ }, { ready = true; changed++ }, again) }
    val first = Onboarding.STEPS.first()
    val back = { if (ready) ready = false else nav.back() }
    Row(Modifier.fillMaxSize().onBackKey(enabled = step != first || ready) { back() }) {
        SetupList(nav.items(if (ready) "" else step, changed), if (ready) "" else step) { step = it; ready = false }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            key(step, ready) {
                TvStepPage(Modifier.fillMaxSize()) {
                    if (ready) ReadyStep(settings, atReady, onStart = { io.github.pedrubik2000.kumapie.lang.CopiedList.clear(prefs); Startup.onboard(prefs); onDone() }, onSettings = { io.github.pedrubik2000.kumapie.lang.CopiedList.clear(prefs); Startup.onboard(prefs); onSettings(it) })
                    else StepBody(settings, pairing, nav, step, again) { lang = it }
                }
            }
            HintBar()
        }
    }
    BackHandler(enabled = step != first || ready) { back() }
}

internal class StepNav(val settings: Settings, val step: () -> String, val set: (String) -> Unit, val finish: () -> Unit, val again: Boolean = false) {
    private val prefs get() = settings.prefs
    val total = Onboarding.counted(true).size

    fun number(s: String) = Onboarding.counted(true).indexOf(s) + 1

    fun caption(s: String) = tr("Step %1\$d of %2\$d", number(s), total) + " · " + if (s in Onboarding.FORCED) tr("Needed") else tr("Optional")

    fun advance(from: String) {
        Onboarding.markDone(prefs, from)
        val done = Onboarding.done(prefs)
        val after = Onboarding.STEPS.dropWhile { it != from }.drop(1)
        val next = if (again) after.firstOrNull() else after.firstOrNull { it !in done } ?: Onboarding.next(done, true)
        if (next == null) finish() else set(next)
    }

    fun back() { Onboarding.STEPS.let { s -> s.getOrNull(s.indexOf(step()) - 1)?.let(set) } }

    private fun detail(): Map<String, String> = buildMap {
        DeviceSync.with(settings)?.let { put(Onboarding.SYNC, tr("Paired with %s", it.name)) }
        put(Onboarding.WATCHING, if (settings.plainWords) tr("Plain subtitles") else tr("Colours on"))
        if (settings.anilist.isNotBlank()) put(Onboarding.SHOWS, settings.anilist)
        listOfNotNull("Real-Debrid".takeIf { Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty() }, tr("Torrents").takeIf { settings.torrents })
            .takeIf { it.isNotEmpty() }?.let { put(Onboarding.SOURCES, it.joinToString(", ")) }
        put(Onboarding.DEVICE, tr(accentPreset(settings.accent).name))
    }

    fun copiedLines(): List<String> = io.github.pedrubik2000.kumapie.lang.CopiedList.lines(prefs)

    fun copiedFrom(): String = prefs.getString(Onboarding.HUB, "").orEmpty()

    @Suppress("UNUSED_PARAMETER")
    fun items(current: String, changed: Int = 0) = Onboarding.list(Onboarding.done(prefs), Onboarding.copied(prefs), true, detail(), current, hub = prefs.getString(Onboarding.HUB, "").orEmpty())
}

@Composable
private fun SetupList(items: List<Onboarding.Item>, current: String, onOpen: (String) -> Unit) {
    Column(Modifier.width(300.dp).fillMaxHeight().background(Arcade.band).padding(horizontal = 20.dp, vertical = 28.dp).focusGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caps(tr("Setup"), color = Colors.text, fontSize = 22.sp, modifier = Modifier.padding(bottom = 12.dp, start = 12.dp))
        items.forEach { SetupRow(it, it.step == current, onOpen) }
    }
}

@Composable
private fun SetupRow(item: Onboarding.Item, here: Boolean, onOpen: (String) -> Unit) {
    val settled = item.state == Onboarding.State.DONE || item.state == Onboarding.State.COPIED
    val source = remember(item.step) { MutableInteractionSource() }
    var raw by remember(here) { mutableStateOf(false) }
    val focused = raw && settled && !here
    Row(Modifier.fillMaxWidth()
        .then(if (settled && !here) Modifier.hint(HintKind.CHOOSE).tvFocus { raw = it }.clickable(interactionSource = source, indication = null, role = Role.Button) { onOpen(item.step) } else Modifier)
        .background(if (focused) Arcade.accent else Color.Transparent)
        .then(if (here) Modifier.drawBehind { drawRect(Colors.accent, size = Size(5.dp.toPx(), size.height)) } else Modifier)
        .padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (here) "●" else if (settled) "✓" else "○", color = if (focused) Color.Black else Colors.accent, fontSize = 18.sp)
        Column {
            Text(item.label, color = if (focused) Color.Black else Colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(item.sub, color = if (focused) Color.Black.copy(alpha = 0.7f) else Colors.dim, fontSize = 14.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun TvContinue(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PrimaryButton(onClick = onClick, modifier = modifier.hint(HintKind.CHOOSE)) { Caps(label) }

@Composable
internal fun TvLink(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Text(text, color = if (focused) Color.Black else Colors.text, fontSize = 16.sp, textDecoration = TextDecoration.Underline,
        modifier = modifier.hint(HintKind.CHOOSE).tvFocus { focused = it }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .background(if (focused) Arcade.accent else Color.Transparent).padding(horizontal = 4.dp, vertical = 3.dp))
}

@Composable
internal fun PhonePage(settings: Settings, part: SetupPart = SetupPart.ALL, onSaved: () -> Unit = {}, heading: Boolean = true) {
    var saved by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val page = remember { SetupPage(settings, context.applicationContext, part) { saved++; onSaved() } }
    val url = remember { page.start() }
    DisposableEffect(Unit) { onDispose { page.stop() } }
    val aniList = part == SetupPart.ANILIST
    if (part == SetupPart.WORDS && url == null) return Text(tr("network error"), color = Colors.dim)
    if (heading) Heading(if (aniList) tr("Log in to AniList from your phone") else tr("Set up kumapie from your phone"))
    if (url == null) return Text(if (aniList) tr("This TV isn't on a home network: connect it, then log in here.") else tr("This TV isn't on a home network: connect it, or add the keys in Settings later."), color = Colors.dim)
    Row(Modifier.padding(top = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
        val qr = remember(url) { qr(url, 480) }
        Image(qr.asImageBitmap(), null, Modifier.size(200.dp).background(Color.White).padding(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Scan this with your phone's camera (on the same Wi-Fi), or open:"), color = Colors.text, fontSize = 16.sp)
            Text(url, color = Colors.accent, fontSize = 16.sp)
            Text(when (part) {
                SetupPart.WORDS -> tr("A Jiten known-words export: .csv, or one word per line")
                SetupPart.ANILIST -> tr("There: the AniList login link and the token field.")
                SetupPart.KEYS -> tr("There: your Jimaku key and your Real-Debrid token.")
                SetupPart.ALL -> tr("There: your Jimaku key, your Real-Debrid token and your AniList login.")
            }, color = Colors.dim, fontSize = 16.sp)
            if (part == SetupPart.WORDS) {
                if (saved > 0) Text(tr("%d words imported as known.", japaneseKnown(context, settings).importedCount()), color = Colors.text)
                return@Column
            }
            @Suppress("UNUSED_EXPRESSION") saved
            val p = settings.prefs
            @Composable fun row(ok: Boolean, what: String) = Text((if (ok) "✓ " else "· ") + what, color = if (ok) Colors.text else Colors.dim, fontSize = 16.sp)
            if (!aniList) {
                row(settings.jimakuKey.isNotEmpty(), tr("Japanese subtitles (Jimaku)"))
                row(settings.addons.any { "torrentio.strem.fun" in it } && (settings.torrents || io.github.pedrubik2000.kumapie.data.Startup.rdKey(settings.rdToken, settings.addons).isNotEmpty()), tr("Videos (Torrentio)"))
                row(Addons.OPENSUBTITLES in settings.addons, tr("English subtitles (OpenSubtitles)"))
            }
            if (part != SetupPart.KEYS) row(settings.anilistToken.isNotEmpty(), tr("AniList login: your lists stay in step"))
        }
    }
}

@Composable
fun RdMissingLine(settings: Settings, onSettings: () -> Unit) {
    if (!io.github.pedrubik2000.kumapie.data.Startup.rdMissing(settings) || videoFolder(settings) != null) return
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    DisposableEffect(Unit) {
        MissingKeyLine.shown = true
        onDispose {
            MissingKeyLine.shown = false
            MissingKeyLine.focused = false
            MissingKeyLine.from = null
        }
    }
    Button(onClick = onSettings, modifier = Modifier.fillMaxWidth().wrapContentWidth().padding(top = 24.dp).focusRequester(MissingKeyLine.focus)
        .onFocusChanged { MissingKeyLine.focused = it.isFocused }.onPreviewKeyEvent { e ->
            if (e.key != Key.DirectionDown) false
            else {
                if (e.type == KeyEventType.KeyDown && !MissingKeyLine.down()) focusManager.moveFocus(FocusDirection.Down)
                true
            }
        }) {
        Text(tr("Real-Debrid key missing: no video will play"))
    }
}

internal fun qr(text: String, size: Int): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val px = IntArray(size * size) { if (m[it % size, it / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.RGB_565)
}

