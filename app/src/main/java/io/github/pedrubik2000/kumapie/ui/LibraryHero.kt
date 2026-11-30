package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty

internal val HERO_BOTTOM = 212.dp

@Stable
internal class LibFocus {
    var id by mutableStateOf<Any?>(null)
}

@Composable
internal fun LibraryHero(items: List<Mine>, focus: LibFocus, api: Discovery, levels: Levels?) {
    val m = items.firstOrNull { it.anilistId == focus.id } ?: items.firstOrNull()
    val target = remember(m) { m?.let(::ListTarget) }
    HeroStrip(target, api, m?.let(::libraryStatus).orEmpty(), m?.shown().orEmpty(),
        m?.let { factLine(ListTarget(it).facts(), it.average.takeIf { a -> a > 0 }?.let { a -> tr("AniList %d", a) }) }.orEmpty(), m?.let { levels?.of(it.kitsuId) }, m != null)
}

private val STRIP_LEFT = Brush.horizontalGradient(*eased(0f to 1f, 0.3f to 0.92f, 0.55f to 0.8f, 0.8f to 0.62f, 1f to 0.42f))

@Composable
internal fun HeroStrip(target: HeroTarget?, api: Discovery, eyebrow: String, title: String, facts: String, level: TitleDifficulty?, shown: Boolean) {
    Box(Modifier.fillMaxWidth().height(300.dp)) {
        HeroBackdrop(heroPicture(target, api), { HOME_FADE_SHORT }, Modifier.matchParentSize(), STRIP_LEFT, HOME_BOTTOM, HOME_TOP)
        if (shown) Column(Modifier.padding(start = CONTENT_START, top = 64.dp, end = 28.dp).fillMaxWidth()) {
            Caps(eyebrow, color = Colors.text, fontSize = 14.sp, mono = true)
            Text(title, color = Colors.text, fontFamily = lookFace(title), fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(facts, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            level?.let { Box(Modifier.padding(top = 4.dp)) { DifficultyLine(it) } }
        }
    }
}
