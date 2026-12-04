package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.BestForYou
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitleLevels
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.DUEL_SIZE
import io.github.pedrubik2000.kumapie.ui.DiscoverMode
import io.github.pedrubik2000.kumapie.ui.LookFonts
import androidx.compose.ui.unit.em
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.PickStore
import io.github.pedrubik2000.kumapie.ui.bandColour
import io.github.pedrubik2000.kumapie.ui.bestItems
import io.github.pedrubik2000.kumapie.ui.scaleTo10
import io.github.pedrubik2000.kumapie.ui.whyLines
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.candidates
import io.github.pedrubik2000.kumapie.ui.factLine
import io.github.pedrubik2000.kumapie.ui.planningOrder
import io.github.pedrubik2000.kumapie.ui.shown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MODE_KEY = "discover_mode_phone"
private const val REFRESH_EVERY_MS = 10 * 60_000L
private const val ART_RATIO = 16f / 9f
private var lastRead = 0L

internal fun Settings.discoverMode(): DiscoverMode =
    DiscoverMode.entries.firstOrNull { it.name == prefs.getString(MODE_KEY, null) } ?: if (anilistToken.isNotEmpty()) DiscoverMode.PICK else DiscoverMode.BROWSE

internal fun Settings.saveDiscoverMode(mode: DiscoverMode) = prefs.edit().putString(MODE_KEY, mode.name).apply()

@Composable
internal fun DiscoverSegments(mode: DiscoverMode, onMode: (DiscoverMode) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        DiscoverMode.entries.forEach { m ->
            val on = m == mode
            Text(m.label(), color = if (on) Color.Black else Colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).background(if (on) Colors.accent else block(10)).selectable(on, role = Role.RadioButton) { onMode(m) }
                    .padding(horizontal = 6.dp, vertical = 14.dp))
        }
    }

@Composable
internal fun DiscoverFrame(mode: DiscoverMode, onMode: (DiscoverMode) -> Unit, onBack: () -> Unit, search: @Composable (Modifier) -> Unit, body: @Composable (Modifier) -> Unit) {
    val browsing = mode == DiscoverMode.BROWSE
    if (wide()) Column(Modifier.fillMaxSize().background(Colors.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Discover").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = 0.14.em, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (browsing) search(Modifier.width(240.dp))
                DiscoverSegments(mode, onMode, Modifier.width(300.dp))
            }
        }
        body(Modifier.weight(1f).fillMaxWidth())
    } else Scaffold(containerColor = Colors.background, topBar = { DiscoverHeader(onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            DiscoverSegments(mode, onMode, Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp))
            if (browsing) search(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp))
            body(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

private class Planning(val list: List<Mine>?, val failed: Boolean = false)

/** What one Discover visit keeps while a played title covers it: the open title, the pick and its duel, the scroll. */
class DiscoverKeep(settings: Settings, start: Found?) {
    val open = mutableStateOf(start)
    val pick = PickState(PickStore(settings.prefs)).also { it.ready = true }
    val column = androidx.compose.foundation.lazy.LazyListState()
    val grid = androidx.compose.foundation.lazy.grid.LazyGridState()
    val rows = mutableMapOf<Int, androidx.compose.foundation.lazy.LazyListState>()
}

@Composable
private fun rememberPlanning(settings: Settings, attempt: Int): State<Planning> = produceState(Planning(null), settings.anilist, settings.anilistToken, attempt) {
    val user = settings.anilist
    if (settings.anilistToken.isEmpty() || user.isEmpty()) {
        value = Planning(emptyList())
        return@produceState
    }
    val cached = withContext(Dispatchers.IO) { AniListLists.cached(settings.prefs, user) }
    if (cached.isNotEmpty()) value = Planning(cached)
    if (cached.isNotEmpty() && System.currentTimeMillis() - lastRead < REFRESH_EVERY_MS) return@produceState
    runCatching { AniListLists.refresh(settings.prefs, user, settings.anilistToken) }.onSuccess {
        lastRead = System.currentTimeMillis()
        value = Planning(it)
    }.onFailure { if (cached.isEmpty()) value = Planning(null, true) }
}

@Composable
internal fun rememberLevelOf(all: List<Mine>?, ids: List<String>): (String) -> TitleDifficulty? {
    val context = LocalContext.current
    val queue by produceState<JitenQueue?>(null) {
        value = withContext(Dispatchers.IO) { TitleLevels.of(context, BuildConfig.VERSION_NAME).also { TitleLevels.start(context, BuildConfig.VERSION_NAME) } }
    }
    val q = queue ?: return { null }
    val got by q.results.collectAsState()
    LaunchedEffect(q, all, ids) {
        withContext(Dispatchers.Default) {
            all?.let { l -> q.know(l.associate { it.kitsuId to it.anilistId }) }
            q.ask(ids, true)
        }
    }
    return { k -> got[k] ?: q.cached(k) }
}

@Composable
internal fun DiscoverModes(library: Library, pick: PickState, mode: DiscoverMode, onOpen: (Found) -> Unit, onBrowse: () -> Unit, modifier: Modifier = Modifier) {
    val settings = library.settings
    var attempt by remember { mutableIntStateOf(0) }
    val plan by rememberPlanning(settings, attempt)
    val lists = plan.list
    val ranked by produceState<List<Mine>?>(null, lists) { value = lists?.let { l -> withContext(Dispatchers.Default) { planningOrder(l) } } }
    val field = remember(ranked, pick.hidden) { ranked?.let { candidates(it, pick.hidden) } }
    val levelOf = rememberLevelOf(lists, field.orEmpty().take(DUEL_SIZE + 1).map { it.kitsuId })
    val describe: suspend (Mine) -> String = { m ->
        if (m.kitsuId.isEmpty()) "" else runCatching { library.discovery.discoverMeta("anime", "kitsu:" + m.kitsuId).optString("description") }.getOrDefault("")
    }
    val items = remember(lists) { lists?.let(::bestItems).orEmpty() }
    val format = settings.anilistFormat
    val whyOf: suspend (Mine) -> List<String> = remember(items, format) { { m -> withContext(Dispatchers.Default) { whyLines(m, BestForYou.why(items, m.anilistId), scaleTo10(format)) } } }
    Box(modifier.fillMaxSize()) {
        when {
            settings.anilistToken.isEmpty() -> NothingToPick(tr("Log in with AniList to see your lists here"), "", onBrowse)
            plan.failed -> NothingToPick(tr("Couldn't load your Planning list"), "", { attempt++ }, tr("Try again"))
            field == null -> Text(tr("Loading…"), color = Colors.dim, modifier = Modifier.padding(24.dp))
            mode == DiscoverMode.DUEL -> DuelPhone(pick, field, ranked.orEmpty(), levelOf, describe, onOpen, onBrowse)
            else -> PickPhone(pick, field, levelOf, describe, whyOf, onOpen, onBrowse)
        }
    }
}

@Composable
internal fun NothingToPick(title: String, hint: String, onClick: () -> Unit, label: String = tr("Open Browse")) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (hint.isNotEmpty()) Text(hint, color = Colors.dim, fontSize = 14.sp, textAlign = TextAlign.Center)
        Pill(label, onClick, primary = true, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
    }

@Composable
internal fun DifficultyText(level: TitleDifficulty?, modifier: Modifier = Modifier) {
    level ?: return
    Text(buildAnnotatedString {
        append(tr("Difficulty") + " ")
        withStyle(SpanStyle(color = bandColour(level.band), fontWeight = FontWeight.Bold)) { append("${level.percent}%") }
        append(" · " + level.label)
    }, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
internal fun DifficultyBadge(level: TitleDifficulty?, modifier: Modifier = Modifier) {
    level ?: return
    Text("${level.percent}%", color = Color.White, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 11.sp,
        modifier = modifier.padding(6.dp).background(bandColour(level.band)).padding(horizontal = 5.dp, vertical = 2.dp))
}

internal fun pickFacts(m: Mine): String =
    factLine(m.year.takeIf { it > 0 }?.toString(), m.episodes?.let { tr("%d ep", it) }, m.average.takeIf { it > 0 }?.let { tr("AniList %d", it) })

/** Japanese lines wrap between phrases, never inside a word. */
internal val JA_PHRASES = androidx.compose.ui.text.TextStyle(localeList = androidx.compose.ui.text.intl.LocaleList("ja"),
    lineBreak = androidx.compose.ui.text.style.LineBreak(androidx.compose.ui.text.style.LineBreak.Strategy.Balanced,
        androidx.compose.ui.text.style.LineBreak.Strictness.Strict, androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase))

internal fun jaFace(text: String) = if (text.any { it.code >= 0x3000 }) LookFonts.jpBig else LookFonts.ui

/**
 * A Japanese name wrapping between phrases ([JA_PHRASES]); a katakana word with no break point inside it (プリンセスハート)
 * that would still be cut mid-word shrinks the font 10 % a step, down to 70 %, until it fits (his pick, 2026-12-03).
 */
@Composable
internal fun JaName(text: String, style: androidx.compose.ui.text.TextStyle, maxLines: Int, modifier: Modifier = Modifier) {
    var scale by remember(text) { mutableStateOf(1f) }
    var ready by remember(text) { mutableStateOf(false) }
    val base = style.merge(JA_PHRASES)
    Text(text, style = base.copy(fontSize = base.fontSize * scale, lineHeight = if (base.lineHeight.isSp) base.lineHeight * scale else base.lineHeight),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { l -> if (scale > 0.75f && cutsKatakana(text, l)) scale -= 0.1f else ready = true })
}

private fun katakana(c: Char) = c in 'ァ'..'ヺ' || c == 'ー'

internal fun cutsKatakana(text: String, l: androidx.compose.ui.text.TextLayoutResult) =
    (0 until l.lineCount - 1).any { i -> val e = l.getLineEnd(i); e in 1 until text.length && katakana(text[e - 1]) && katakana(text[e]) }

@Composable
internal fun Name(m: Mine, size: Int, modifier: Modifier = Modifier) {
    val name = m.shown()
    JaName(name, androidx.compose.ui.text.TextStyle(color = Colors.text, fontFamily = jaFace(name), fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size + 6).sp), 2, modifier)
    m.romaji.takeIf { it.isNotEmpty() && it != name }?.let { Text(it, color = Colors.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
internal fun TitleBlock(m: Mine, level: TitleDifficulty?, describe: suspend (Mine) -> String, wide: Boolean, buttons: @Composable ColumnScope.() -> Unit) {
    val description by produceState("", m.anilistId) { value = describe(m).replace(Regex("""\s+"""), " ") }
    val art = @Composable { modifier: Modifier ->
        Box(modifier.aspectRatio(ART_RATIO).background(block(6))) {
            AsyncImage(m.banner.ifEmpty { m.cover }, m.shown(), contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            DifficultyBadge(level)
        }
    }
    val text = @Composable {
        Name(m, if (wide) 34 else 28, Modifier.padding(top = 12.dp))
        Text(pickFacts(m), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(m.genres.take(3).joinToString(", "), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        DifficultyText(level)
        if (description.isNotEmpty()) Text(description, color = Colors.dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
    }
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        art(Modifier.weight(1f))
        Column(Modifier.weight(1f)) {
            text()
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
        }
    } else Column {
        art(Modifier.fillMaxWidth())
        text()
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
    }
}

@Composable
internal fun NotForMeList(pick: PickState, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val count = remember(pick.hidden) { pick.neverList().size }
    if (count == 0) return
    Row(modifier.fillMaxWidth().background(block(6)).clickable { open = true }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Not for me: %d titles", count), color = Colors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("›", color = Colors.dim, fontSize = 16.sp)
    }
    if (open) {
        var list by remember { mutableStateOf(pick.neverList()) }
        AccentSheet({ open = false }) {
            CapsLabel(tr("Not for me"), Modifier.padding(bottom = 4.dp), Colors.dim)
            Text(tr("Tap a title to put it back in your picks."), color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
            list.forEach { (id, name) ->
                SheetAction(name.ifEmpty { "#$id" }) {
                    pick.unhide(id)
                    list = pick.neverList()
                    if (list.isEmpty()) open = false
                }
            }
        }
    }
}
