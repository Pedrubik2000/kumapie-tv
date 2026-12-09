package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr

internal val TOP_CARD_TOP = 56.dp
internal val TOP_CARD_H = 280.dp
private val TOP_LOGO_W = 220.dp

@Composable
internal fun HomeHero(focus: HomeFocus, warm: Pair<String, String>, api: Discovery, first: FocusRequester, below: FocusRequester,
                      emptyHome: Boolean, hasBelow: Boolean, onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        GlyphWarm(warm.first, warm.second, Modifier.matchParentSize())
        if (focus.tall) {
            HeroPicture(focus.target, api)
            HeroTop(focus, first, below, api, emptyHome, hasBelow, onPlay, onShow, onDiscover)
        }
    }
}

@Composable
private fun HeroPicture(shown: HeroTarget?, api: Discovery) {
    val asked = shown?.let { cardBanner(it.key, it.fallback(), it.type(), api, it.kitsu() != null) }.orEmpty()
    var picture by remember { mutableStateOf("") }
    if (asked != PENDING) picture = asked.replace("/t/p/w780/", "/t/p/w1280/")
    val context = LocalContext.current
    LaunchedEffect(picture) { if (shown is ResumeTarget && picture.isNotEmpty()) Backdrops.putHero(context, picture) }
    val logo = heroLogo(shown, api)
    Box(Modifier.padding(start = RAIL, top = TOP_CARD_TOP, end = 24.dp).fillMaxWidth().height(TOP_CARD_H).clip(PosterSlab)) {
        Cover(picture, "", Modifier.fillMaxSize(), showTitle = false, alignment = Alignment.Center, description = null, hero = true)
        Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 18.dp).width(TOP_LOGO_W)) {
            HeroTitle((shown as? ResumeTarget)?.title().orEmpty(), 30, logo)
        }
    }
}

@Composable
private fun HeroTop(focus: HomeFocus, first: FocusRequester, below: FocusRequester, api: Discovery, emptyHome: Boolean, hasBelow: Boolean,
                    onPlay: (Show, Episode) -> Unit, onShow: (Show) -> Unit, onDiscover: () -> Unit) {
    when (val t = focus.target) {
        is ResumeTarget -> ResumeText(t, focus, first, below, onPlay, onShow)
        null -> Column(Modifier.padding(start = RAIL, top = 72.dp, end = 32.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HeroLabel("AniList")
            Text(tr("Find something to watch in Discover: what you play shows up here."), color = Colors.text, fontSize = 20.sp)
            Button(onClick = onDiscover, modifier = (if (emptyHome) Modifier.focusRequester(first) else Modifier).then(focus.forget()).then(focus.settled())
                .focusProperties { if (emptyHome) down = if (hasBelow) below else FocusRequester.Cancel }) { Text(tr("Find something to watch").uppercase(), style = Arcade.caps) }
        }
        else -> Unit
    }
}
