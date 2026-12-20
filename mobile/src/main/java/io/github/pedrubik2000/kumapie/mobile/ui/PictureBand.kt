package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.PicturePick
import io.github.pedrubik2000.kumapie.ui.PicturePreview
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.pictureLabel
import io.github.pedrubik2000.kumapie.ui.rememberPicturePick

@Composable
internal fun heroArt(library: Library, s: Show, e: Episode): Any? {
    val context = LocalContext.current
    var big by remember(s.id, PicturePreview.version) { mutableStateOf(Backdrops.saved(context, s.id)) }
    if (s.kind == "stream") LaunchedEffect(s.id, PicturePreview.version) {
        if (big == null) big = Backdrops.get(context, library.discovery, if (e.id == s.id) "movie" else "series", s.id)
    }
    return PicturePreview.of(s.id) ?: big ?: art(library, s, e)
}

@Composable
internal fun phonePicture(show: Show, fallback: Any?): Any? {
    val context = LocalContext.current
    return remember(show.id, PicturePreview.version) { Backdrops.chosen(context, show.id) } ?: fallback
}

@Composable
internal fun PictureBand(p: ContinuePick, library: Library, onDone: () -> Unit) {
    val context = LocalContext.current
    val pick = rememberPicturePick(p.show, p.episode, library.discovery)
    if (!wide()) return AccentSheet(onDone) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CapsLabel(tr("Change picture"))
            Text(p.show.shown, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AsyncImage(if (pick.at == 0) p.automatic else pick.current?.url, null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(144.dp))
            Flipper(pick)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                LookButton(onDone) { CapsText(tr("Cancel")) }
                LookButton({ pick.save(context); onDone() }, enabled = pick.current != null, primary = true) { CapsText(tr("Use this")) }
            }
        }
    }
    BackHandler(onBack = onDone)
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) {}) {
        Column(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = GUTTER, end = 24.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) {
                    CapsLabel(tr("Change picture"))
                    Text(p.show.shown, color = Colors.text, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Flipper(pick)
                LookButton({ pick.save(context); onDone() }) { CapsText(tr("Use this")) }
                LookButton(onDone) { CapsText(tr("Cancel")) }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(Colors.accent))
        }
    }
}

@Composable
private fun Flipper(pick: PicturePick) {
    val list = pick.all
    Column(Modifier.width(400.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().background(Colors.accent), verticalAlignment = Alignment.CenterVertically) {
            Arrow("◀", tr("Previous")) { pick.step(-1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text((pick.current?.let { pictureLabel(it) } ?: tr("Loading pictures…")).uppercase(), color = Color.Black,
                    fontFamily = LookFonts.caps, fontSize = 18.sp, letterSpacing = 0.06.em, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (list != null) Text(tr("%1\$s of %2\$s", (pick.at + 1).toString(), list.size.toString()), color = Color.Black, fontSize = 11.sp)
            }
            Arrow("▶", tr("Next")) { pick.step(1) }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                list?.indices?.forEach { i -> Box(Modifier.size(if (i == pick.at) 16.dp else 7.dp, 3.dp).background(if (i == pick.at) Colors.accent else block(14))) }
            }
            pick.inUseLabel?.let { Text(tr("In use: %s", it), color = Colors.dim, fontSize = 12.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun Arrow(glyph: String, label: String, onClick: () -> Unit) =
    Box(Modifier.size(56.dp).clickable(onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(glyph, color = Color.Black, fontSize = 18.sp)
    }
