package io.github.pedrubik2000.kumapie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.isLast
import io.github.pedrubik2000.kumapie.data.mediaOfTitle
import io.github.pedrubik2000.kumapie.data.AniListNext
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.rememberRelated
import io.github.pedrubik2000.kumapie.i18n.tr

internal object OpenTitle {
    var found by mutableStateOf<Found?>(null)
    var back by mutableStateOf(false)
}

class FinaleState(val titleId: String, val show: String, val type: String, val leave: () -> Unit) {
    var on by mutableStateOf(false)
    var shown by mutableStateOf(false)
    var media by mutableStateOf<Int?>(null)
}

@Composable
fun FinaleHost(settings: Settings, episodeId: String, show: String, type: String, leave: () -> Unit, content: @Composable (FinaleState) -> Unit) {
    val addons = remember { Addons(settings.addons, settings.prefs) }
    val state = remember(episodeId) { FinaleState(AniListSync.titleOf(episodeId).orEmpty(), show, type, leave) }
    LaunchedEffect(state.shown) { if (state.shown) addons.finished(episodeId, type) }
    LaunchedEffect(episodeId) {
        state.on = addons.isLast(type, episodeId)
        if (state.on) addons.lastOfSeries(episodeId)
        state.media = mediaOfTitle(state.titleId, settings.prefs)
    }
    Box(Modifier.fillMaxSize()) {
        content(state)
        if (state.shown) FinishScreen(settings, state, addons)
    }
}

@Composable
internal fun FinishScreen(settings: Settings, finale: FinaleState, api: Discovery) {
    val media = finale.media
    val logo = finaleLogo(finale, api)
    val head by produceState<AniListNext.Head?>(null, media) { value = media?.let { AniListNext.head(it, settings.prefs) } }
    val related = rememberRelated(settings, finale.titleId.takeIf { media != null })
    val writer = remember { AniListSync(settings.prefs) }
    val score = remember { Stepper(listOf(0.0), 0.0) { writer.score(finale.titleId, it) } }
    var seen by remember { mutableStateOf<AniListSync.Seen?>(null) }
    LaunchedEffect(media) {
        if (media == null) return@LaunchedEffect
        seen = runCatching { settings.withAniList { writer.read(it, finale.titleId) } }.getOrNull()?.also { s ->
            scoreSteps(s.format ?: settings.anilistFormat).let { score.rebase(scoreStart(it, s.entry.score), it) }
        }
    }
    CommitSoon(score)
    DisposableEffect(score) { onDispose { score.commit() } }
    val leave: (Found?, Boolean) -> Unit = { found, back -> OpenTitle.back = back; OpenTitle.found = found; finale.leave() }
    val series = finale.titleId.takeIf { it.isNotEmpty() }?.let { Found(it, finale.type, head?.native?.ifEmpty { null } ?: finale.show, head?.cover.orEmpty(), head?.year.orEmpty(), head?.banner.orEmpty()) }
    BackHandler { leave(series, true) }
    val scoreFocus = remember { FocusRequester() }
    val firstPoster = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(seen != null, related.any) {
        if (placed || seen == null && !related.any) return@LaunchedEffect
        placed = true
        if (seen != null) scoreFocus.focusSoon() else firstPoster.focusSoon()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Hero(head, finale, seen, score, scoreFocus, settings.anilistFormat, logo)
            RelatedRows(related, HintKind.FINISH, firstPoster, Modifier.padding(start = 48.dp, bottom = 40.dp)) { leave(it, false) }
        }
        HintBar()
    }
}

@Composable
private fun Hero(head: AniListNext.Head?, finale: FinaleState, seen: AniListSync.Seen?, score: Stepper<Double>, focus: FocusRequester, savedFormat: String, logo: String?) {
    Box(Modifier.fillMaxWidth().height(250.dp)) {
        head?.banner?.takeIf { it.isNotEmpty() }?.let { HeroBackdrop(it, { HOME_FADE_SHORT }, Modifier.fillMaxSize(), HOME_LEFT, HOME_BOTTOM, HOME_TOP) }
        Column(Modifier.padding(start = 48.dp, top = 32.dp)) {
            HeroLabel(tr("Finished"))
            LogoTitle(logo) { FitTitle(head?.native?.ifEmpty { null } ?: finale.show, 42, 1, Modifier.padding(top = 4.dp), Colors.text, look = true, tight = true) }
            head?.romaji?.takeIf { it.isNotEmpty() && it != head.native }?.let { Text(it, color = Colors.text, fontSize = 13.sp, fontFamily = LookFonts.ui) }
            head?.let { Text(heroMeta(it, seen), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp)) }
            if (seen != null) Row(Modifier.padding(top = 14.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val format = seen.format ?: savedFormat
                StepRow(tr("Your score"), scoreLabel(score.shown ?: 0.0, format) + if ((score.shown ?: 0.0) > 0) " / ${AniList.maxScore(format)}" else "",
                    Modifier.width(280.dp).focusRequester(focus), score::step, score::commit, valueMax = 160.dp, minHeight = 38.dp, hint = HintKind.FINISH)
                if (seen.entry.status == "COMPLETED") Text("✓ " + tr("Completed on AniList"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp)
            }
        }
    }
}

private fun heroMeta(head: AniListNext.Head, seen: AniListSync.Seen?): String = listOfNotNull(
    head.format.takeIf { it.isNotEmpty() }?.replace('_', ' '),
    head.episodes?.let { total -> tr("%1\$d of %2\$d episodes", seen?.entry?.progress?.takeIf { it > 0 } ?: total, total) },
    head.year.takeIf { it.isNotEmpty() },
).joinToString(" · ")

@Composable
private fun finaleLogo(finale: FinaleState, api: Discovery): String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val id = finale.titleId
    var logo by remember(id) { mutableStateOf(if (id.isEmpty()) "" else Logos.tmdbSaved(context, id) ?: Logos.saved(context, id)) }
    LaunchedEffect(id) {
        if (logo != null && Logos.settled(context, id)) return@LaunchedEffect
        logo = kotlinx.coroutines.withTimeoutOrNull(3000L) { Logos.lookup(context, id) { api.discoverMeta(finale.type, id) } }.orEmpty()
    }
    return logo
}
