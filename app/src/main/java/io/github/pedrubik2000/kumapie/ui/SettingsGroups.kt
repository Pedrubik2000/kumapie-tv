package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DictProfiles
import io.github.pedrubik2000.kumapie.lang.activeProfile
import io.github.pedrubik2000.kumapie.lang.profiles
import io.github.pedrubik2000.kumapie.lang.useProfile
import kotlinx.coroutines.launch

@Composable
internal fun FrequencyStyleRow(settings: Settings) {
    var style by remember { mutableStateOf(settings.frequencyStyle) }
    StepperRow(tr("Word frequency"), tr("On the word card"), if (style == "lists") tr("By list") else tr("Bar")) {
        style = if (style == "lists") "bar" else "lists"
        settings.frequencyStyle = style
    }
}

internal fun Modifier.entry(first: FocusRequester?, on: Boolean): Modifier = if (on && first != null) focusRequester(first) else this

internal object DictOrder {
    fun <T> sorted(items: List<T>, stored: List<String>, folder: (T) -> String, title: (T) -> String): List<T> =
        items.sortedWith(compareBy({ stored.indexOf(folder(it)).let { i -> if (i < 0) Int.MAX_VALUE else i } },
            { io.github.pedrubik2000.kumapie.lang.CardDefinition.rank(title(it)) ?: Int.MAX_VALUE }))
}

@Composable
internal fun SetDictionaries(settings: Settings, first: FocusRequester? = null) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val yomitan = remember { io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.get(context.applicationContext) }
    val all by yomitan.all.collectAsState()
    val version by DictProfiles.version.collectAsState()
    val profiles = remember(version, all) { yomitan.profiles() }
    val choose = profiles.size > 1
    if (choose) {
        val index = profiles.indexOfFirst { it.id == yomitan.activeProfile() }.coerceAtLeast(0)
        val current = profiles[index]
        StepperRow(tr("Profile"), tr("Dictionaries"), if (current.id == DictProfiles.MAIN) tr("Main") else current.name, Modifier.entry(first, true)) {
            yomitan.useProfile(profiles[(index + it).mod(profiles.size)].id)
        }
    }
    val japanese = all.filter { it.lang == Lang.JAPANESE.code }
    val sizes by androidx.compose.runtime.produceState(emptyMap<String, Long>(), japanese) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            japanese.associate { d -> d.folder to java.io.File(yomitan.base, d.folder).walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        }
    }
    val free = remember(all) { yomitan.base.usableSpace }
    var phone by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val rows = remember { mutableMapOf<String, FocusRequester>() }
    val add = remember { FocusRequester() }
    val mb = io.github.pedrubik2000.kumapie.lang.Recommended::mb
    SetNote(tr("The top one shows first everywhere: lookups, the word card and new cards. Same order as on the phone."))
    if (japanese.isEmpty()) SetPlain(tr("None yet."), "")
    japanese.forEachIndexed { i, d ->
        androidx.compose.runtime.key(d.folder) {
            SetRow(d.title, sizes[d.folder]?.let { "${mb(it)} MB" } ?: "", Modifier.focusRequester(rows.getOrPut(d.folder) { FocusRequester() }).entry(first, !choose && i == 0), RowHint.OPEN,
                onOk = { menu = d.folder }) { SetSwitch(d.enabled, it) }
        }
    }
    SetStatus(tr("Free on this TV: %d MB", mb(free)))
    ActionRow(tr("Add a dictionary"), tr("From your phone, with a QR code"), if (phone) tr("Hide the QR code") else tr("Show QR code"), Modifier.focusRequester(add).entry(first, !choose && japanese.isEmpty())) { phone = !phone }
    val shown = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (phone) Column(Modifier.padding(start = 16.dp).bringIntoViewRequester(shown)) { PhonePage(settings, SetupPart.KEYS) }
    androidx.compose.runtime.LaunchedEffect(phone) { if (phone) { kotlinx.coroutines.delay(100); shown.bringIntoView() } }
    val at = japanese.indexOfFirst { it.folder == menu }
    if (menu != null && at >= 0) SourceMenu(japanese[at].title, japanese[at].enabled, at, japanese.size, onClose = { returnTo = menu; menu = null },
        onToggle = { yomitan.setEnabled(japanese[at].folder, !japanese[at].enabled) },
        onMove = { by -> yomitan.move(japanese[at].folder, by) },
        onRemove = {
            val folder = japanese[at].folder
            returnTo = (japanese.getOrNull(at + 1) ?: japanese.getOrNull(at - 1))?.folder ?: ""
            scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { yomitan.delete(folder) }.onFailure { android.util.Log.w("kumapie", "dictionary not removed: $it") } }
            menu = null
        })
    androidx.compose.runtime.LaunchedEffect(menu, returnTo) {
        val to = returnTo
        if (menu == null && to != null) { returnTo = null; runCatching { (if (to.isEmpty()) add else rows.getValue(to)).requestFocus() } }
    }
}

@Composable
internal fun SourceMenu(title: String, enabled: Boolean, at: Int, count: Int, onClose: () -> Unit, onToggle: () -> Unit, onMove: (Int) -> Unit, onRemove: (() -> Unit)? = null) {
    var ask by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("toggle") }
    val toggle = remember { FocusRequester() }
    val up = remember { FocusRequester() }
    val down = remember { FocusRequester() }
    val remove = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(at, ask) {
        val target = when {
            ask -> cancel
            last == "toggle" -> toggle
            last == "remove" -> remove
            last == "down" -> if (at < count - 1) down else up
            else -> if (at > 0) up else down
        }
        target.focusSoon()
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f)).onBackKey(onBack = onClose)) {
            DialogBand {
                if (ask && onRemove != null) {
                    Text(tr("Remove %s?", title), color = Colors.dim, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(onClick = onRemove) { Caps(tr("Yes, remove")) }
                        Button(onClick = { ask = false }, modifier = Modifier.focusRequester(cancel)) { Caps(tr("Cancel")) }
                    }
                } else {
                    ToggleRow(title, tr("On / off"), enabled, Modifier.focusRequester(toggle), onToggle)
                    if (at > 0) Button(onClick = { last = "up"; onMove(-1) }, modifier = Modifier.focusRequester(up)) { Caps(tr("Move up")) }
                    if (at < count - 1) Button(onClick = { last = "down"; onMove(1) }, modifier = Modifier.focusRequester(down)) { Caps(tr("Move down")) }
                    if (onRemove != null) Button(onClick = { last = "remove"; ask = true }, modifier = Modifier.focusRequester(remove)) { Caps(tr("Remove")) }
                }
            }
        }
    }
}

@Composable
internal fun LanguageGroup(settings: Settings, first: FocusRequester) {
    val activity = LocalContext.current as? android.app.Activity
    val menus = listOf("" to tr("The TV's language"), "en" to "English", "es" to "Español")
    var menu by remember { mutableStateOf(settings.menuLanguage) }
    StepperRow(tr("Menu language"), tr("Language of the menus"), (menus.firstOrNull { it.first == menu } ?: menus[0]).second, Modifier.focusRequester(first)) { by ->
        menu = menus[(menus.indexOfFirst { it.first == menu }.coerceAtLeast(0) + by).mod(menus.size)].first
    }
    Debounced(menu) { code ->
        if (code == settings.menuLanguage) return@Debounced
        settings.menuLanguage = code
        if (code.isNotEmpty()) settings.speaks = code
        SettingsFocus.returning = true; SettingsFocus.reopen = true
        activity?.recreate()
    }
    AccentRow(settings)
}
