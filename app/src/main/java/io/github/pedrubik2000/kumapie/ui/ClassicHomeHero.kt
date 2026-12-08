package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun ClassicHomeHero(focus: HomeFocus, warm: Pair<String, String>, api: Discovery, levels: Levels?, first: FocusRequester, below: FocusRequester,
                      emptyHome: Boolean, hasBelow: Boolean, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit) {
    val picture = heroPicture(focus.target, api)
    val logo = heroLogo(focus.target, api)
    Box(Modifier.fillMaxWidth().height(HERO_HEIGHT)) {
        GlyphWarm(warm.first, warm.second, Modifier.matchParentSize())
        HeroBackdrop(picture, { if (focus.tall) FADE_TALL else HOME_FADE_SHORT }, Modifier.matchParentSize(), HOME_LEFT, HOME_BOTTOM, HOME_TOP)
        when (val t = focus.target) {
            is ResumeTarget -> ClassicResumeText(t, focus, first, below, onPlay, onShow, logo)
            is ContinueTarget -> {
                val now = System.currentTimeMillis() / 1000
                ClassicInfoText(t, t.facts(), listOfNotNull(t.airsAt(now)?.let { soonPill(t.episode, it, now) }), levels, logo)
            }
            is ListTarget -> ClassicInfoText(t, t.facts(), t.chips(), levels, logo)
            is FoundTarget -> Unit
            null -> Column(Modifier.padding(start = RAIL, top = 72.dp, end = 32.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HeroLabel("AniList")
                Text(tr("Find something to watch in Discover: what you play shows up here."), color = Colors.text, fontSize = 20.sp)
                Button(onClick = onDiscover, modifier = (if (emptyHome) Modifier.focusRequester(first) else Modifier).then(focus.forget()).then(focus.settled())
                    .focusProperties { if (emptyHome) down = if (hasBelow) below else FocusRequester.Cancel }) { Text(tr("Find something to watch").uppercase(), style = Arcade.caps) }
            }
        }
    }
}

@Composable
private fun ClassicResumeText(t: ResumeTarget, focus: HomeFocus, first: FocusRequester, below: FocusRequester, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, logo: String?) {
    val e = t.episode
    val now = System.currentTimeMillis() / 1000
    val soon = t.airsAt(now)
    val rf = LocalReviewFirst.current.takeIf { soon == null }
    Column(Modifier.padding(start = RAIL, top = 72.dp, end = 24.dp).width(if (rf != null) 760.dp else 600.dp)) {
        HeroLabel(t.classicEyebrow())
        HeroTitle(t.title(), 52, logo)
        val lead = factLine(e.title, soon?.let { ContinueHidden.airsText(it, now) } ?: resumeLine(e), if (rf != null) null else episodesText(t.mine?.episodes ?: t.show.episodes.size))
        if (rf != null) Text(buildAnnotatedString { withStyle(SpanStyle(color = Arcade.accent)) { append(dueText(rf.due)) }; append(" · " + lead) },
            color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        else MetaLine(lead)
        if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.width(380.dp).padding(top = 12.dp))
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val main = Modifier.hint(HintKind.HERO).focusRequester(first).then(focus.settled()).focusProperties { down = below }
            if (soon == null) {
                Button(onClick = { if (rf != null) rf.start(t.show, e) else onPlay(t.show, e) }, modifier = main) {
                    Text(if (rf != null) tr("Review %1\$d, then play", rf.due).uppercase() + "  ▶" else "▶  " + tr("Resume").uppercase(), style = Arcade.caps)
                }
                if (rf != null) Button(onClick = { onPlay(t.show, e) }, modifier = Modifier.hint(HintKind.HERO).focusProperties { down = below }) { Text(tr("Play now").uppercase(), style = Arcade.caps) }
            } else Text(soonPill(e, soon, now), color = Colors.dim, maxLines = 1, modifier = Modifier.background(block(10)).padding(horizontal = 20.dp, vertical = 12.dp))
            Button(onClick = { TitleEntry.episodes = true; onShow(t.show) }, modifier = (if (soon == null) Modifier else Modifier.focusRequester(first).then(focus.settled())).hint(HintKind.HERO).focusProperties { down = below }) { Text(tr("Episodes").uppercase(), style = Arcade.caps) }
        }
    }
}

@Composable
private fun ClassicInfoText(t: HeroTarget, facts: String, chips: List<String>, levels: Levels?, logo: String? = "") {
    Column(Modifier.padding(start = RAIL, top = 56.dp, end = 24.dp).width(900.dp)) {
        HeroLabel(t.classicEyebrow())
        HeroTitle(t.title(), 44, logo)
        MetaLine(facts)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t is ContinueTarget) episodeStrip(t.episode.number, leftText(t.episode), t.mine?.episodes ?: t.show.episodes.size.takeIf { it > 1 })
                .forEach { ClassicChip(it.text, it.current) }
            chips.forEach { ClassicChip(it, false) }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            levels?.of(t.kitsu())?.let { DifficultyLine(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                KeyCap("OK")
                Text(tr("Open the title page"), color = Colors.dim, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun ClassicChip(text: String, current: Boolean) =
    Text(text, color = if (current) Arcade.accent else Colors.text, fontSize = 14.sp, fontFamily = LookFonts.mono, maxLines = 1,
        modifier = Modifier.background(block(10)).padding(horizontal = 12.dp, vertical = 6.dp))
