package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniListAccount
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val SECTIONS = listOf(
    "watching" to "Watching", "lookup" to "Looking up words", "review" to "Review", "shows" to "Shows",
    "sources" to "Video sources", "sync" to "Sync", "device" to "On this device",
)

private fun titleOf(key: String) = SECTIONS.first { it.first == key }.second

@Composable
fun SettingsScreen(library: Library, onUpdate: (Updater.Release) -> Unit, section: String? = null) {
    var open by remember { mutableStateOf(section?.takeIf { k -> SECTIONS.any { it.first == k } }) }
    var colouring by remember { mutableStateOf(false) }
    if (colouring) return WordColouringScreen(library, onBack = { colouring = false })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        BackHandler(enabled = !wide && open != null) { open = null }
        val title = if (!wide) open?.let(::titleOf) else null
        Scaffold(containerColor = Color.Black, topBar = {
            LookTopBar(tr(title ?: "Settings"), onBack = if (!wide && open != null) ({ open = null }) else null)
        }) { padding ->
            if (wide) Row(Modifier.fillMaxSize().padding(padding)) {
                val k = open ?: SECTIONS.first().first
                Column(Modifier.width(300.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) { SectionRail(k) { open = it } }
                key(k) {
                    Page(Modifier.weight(1f).widthIn(max = 760.dp)) {
                        Text(tr(titleOf(k)), color = Colors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        SectionContent(library, k, onUpdate) { colouring = true }
                    }
                }
            } else when (val k = open) {
                null -> Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp)) {
                    SectionList(library) { open = it }
                }
                else -> Page(Modifier.padding(padding)) { SectionContent(library, k, onUpdate) { colouring = true } }
            }
        }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content)

@Composable
internal fun Part(name: String) = CapsLabel(tr(name), Modifier.padding(top = 14.dp))

@Composable
internal fun OpenRow(title: String, summary: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp).alpha(if (enabled) 1f else 0.5f).background(block(6))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (summary.isNotEmpty()) Text(summary, color = Colors.dim, fontSize = 11.sp, fontFamily = LookFonts.mono)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Colors.dim)
    }
}

@Composable
private fun SectionRail(selected: String, onOpen: (String) -> Unit) {
    CapsLabel(tr("Settings"), Modifier.padding(start = 14.dp, bottom = 14.dp))
    SECTIONS.forEach { (key, title) ->
        val current = key == selected
        Text(tr(title), color = if (current) Colors.text else Colors.dim, fontSize = 16.sp,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.fillMaxWidth().drawBehind { if (current) drawRect(Colors.accent, size = size.copy(width = 3.dp.toPx())) }
                .clickable(role = Role.Tab) { onOpen(key) }.padding(horizontal = 14.dp, vertical = 12.dp))
    }
}

@Composable
private fun SectionList(library: Library, onOpen: (String) -> Unit) {
    val summaries = rememberSummaries(library)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SECTIONS.forEach { (key, title) -> OpenRow(tr(title), summaries[key].orEmpty()) { onOpen(key) } }
    }
}

@Composable
private fun rememberSummaries(library: Library): Map<String, String> {
    val settings = library.settings
    val dicts by library.yomitan.all.collectAsState()
    var slow by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(Unit) {
        slow = withContext(Dispatchers.IO) {
            val learning = settings.learning()
            mapOf(
                "review" to library.languages.all.filter { it.lang.code in learning && it.known.ready }
                    .joinToString(" · ") { "${tr(it.lang.name)} %,d".format(it.known.knownCount()) },
                "sync" to io.github.pedrubik2000.kumapie.lang.DeviceSync.with(settings)?.name.orEmpty(),
            )
        }
    }
    val learning = remember { settings.learning() }
    return slow + mapOf(
        "watching" to settings.subtitles.label(Lang.JAPANESE) + " · " + settings.subtitleStyle.size + " %",
        "lookup" to Lang.ALL.filter { it.code in learning }
            .joinToString(" · ") { l -> "${tr(l.name)} ${dicts.count { it.lang == l.code && it.enabled }}" },
        "shows" to aniListLogins.intValue.let { AniListAccount.summary(settings) },
        "sources" to listOfNotNull("Real-Debrid".takeIf { settings.rdToken.isNotBlank() }, "Jimaku".takeIf { settings.jimakuKey.isNotBlank() })
            .joinToString(" · "),
        "device" to listOf(when (settings.menuLanguage) { "en" -> "English"; "es" -> "Español"; else -> tr("Phone's language") },
            BuildConfig.VERSION_NAME).joinToString(" · "),
    )
}

@Composable
private fun SectionContent(library: Library, key: String, onUpdate: (Updater.Release) -> Unit, onColouring: () -> Unit) {
    val settings = library.settings
    val learning = remember { settings.learning() }
    when (key) {
        "watching" -> WatchingSection(library, learning, onColouring)
        "lookup" -> {
            Part("Dictionaries"); YomitanSection(library)
            Part("Popup"); PopupSize(settings)
            FrequencyStyleRow(settings)
            Part("Word audio"); VoiceSection()
            LookGap(Modifier.padding(top = 8.dp)); HachidoriRow(library)
        }
        "review" -> {
            Part("Cards"); ReviewLimitsSection(library)
            Part("Known words"); KnownWordsSection(library, learning)
        }
        "shows" -> ShowsSection(library)
        "sources" -> VideoSourcesSection(library, learning)
        "sync" -> SyncSection(settings)
        "device" -> DeviceSection(library, onUpdate)
    }
}
