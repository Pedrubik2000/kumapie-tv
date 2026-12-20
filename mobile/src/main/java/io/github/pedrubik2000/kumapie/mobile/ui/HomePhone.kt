package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.NeutralPoster
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun CapsLabel(text: String, modifier: Modifier = Modifier, color: Color = Colors.accent) =
    Text(text.uppercase(), color = color, fontFamily = LookFonts.caps, fontSize = 12.sp, letterSpacing = 0.14.em, modifier = modifier)

@Composable
internal fun PhoneHeader(onRefresh: () -> Unit) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 6.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("KUMAPIE", color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 4.sp,
            modifier = Modifier.weight(1f))
        IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, tr("Refresh"), tint = Colors.text) }
    }

@Composable
internal fun PhoneHero(image: Any?, s: Show, e: Episode, onShow: () -> Unit, onPlay: () -> Unit, onHold: () -> Unit, header: @Composable () -> Unit, stats: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(360.dp).clipToBounds().pointerInput(s, e) { detectTapGestures(onLongPress = { onHold() }) }) {
            NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
            AsyncImage(image, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.4f to Color.Transparent, 0.7f to Color.Black.copy(alpha = 0.6f), 0.97f to Color.Black)))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Color.Black))
            Box(Modifier.align(Alignment.TopStart)) { header() }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) {
                CapsLabel(tr("Continue watching"))
                Text(s.shown, color = Colors.text, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp))
                Text(listOf(e.title, resumeLine(e), tr("%d episodes", s.episodes.size).takeIf { s.episodes.size > 1 }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), color = Colors.text,
                    fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.fillMaxWidth(0.75f).padding(top = 12.dp).height(2.dp))
            }
        }
        Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(tr("Resume"), onPlay, primary = true, icon = Icons.Default.PlayArrow)
            Pill(tr("Episodes"), onShow)
        }
        Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp)) { stats() }
    }
}

@Composable
internal fun PhoneStatsLine(today: String, week: String, total: String, known: String, onClick: () -> Unit) {
    val line = buildAnnotatedString {
        fun part(value: String, label: String) {
            withStyle(SpanStyle(color = Colors.text, fontWeight = FontWeight.Bold)) { append(value.replace(' ', ' ')) }
            append(" " + label.lowercase())
        }
        part(today, tr("Today")); append(" · ")
        part(week, tr("Last 7 days")); append(" · ")
        part(total, tr("In total")); append(" · ")
        part(known, tr("Words known"))
    }
    Text(line, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.clickable(onClick = onClick))
}

@Composable
internal fun PhoneGoing(items: List<Triple<Any?, Show, Episode>>, total: Int, onPlay: (Show, Episode) -> Unit, onHold: (Show, Episode) -> Unit) {
    Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Continue watching").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 13.sp, letterSpacing = 0.14.em)
        Text(tr("%1\$d of %2\$d", 1, total), color = Colors.accent, fontFamily = LookFonts.mono, fontSize = 12.sp)
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        items.forEachIndexed { i, (image, s, e) ->
            Row(Modifier.fillMaxWidth().then(if (i % 2 == 0) Modifier.background(block(6)) else Modifier).combinedClickable(onLongClick = { onHold(s, e) }) { onPlay(s, e) }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("%02d".format(i + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Box(Modifier.width(46.dp).height(66.dp)) {
                    NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
                    AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                Column(Modifier.weight(1f)) {
                    Text(s.shown, color = Colors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(e.title, resumeLine(e)).filter { it.isNotBlank() }.joinToString(" · "), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    if (e.duration > 0) ProgressBar(((e.resume ?: 0.0) / e.duration).toFloat(), Modifier.fillMaxWidth().padding(top = 8.dp).height(2.dp))
                }
            }
        }
    }
}

@Composable
internal fun PhoneTabBar(main: List<Dest>, selected: String = "", more: Boolean = false, onHome: () -> Unit = {}, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().selectableGroup()) {
        PhoneTab(Icons.Default.Home, tr("Home"), selected == "" && !more, 0, onHome)
        main.forEach { d -> PhoneTab(d.icon, d.label, selected == d.label, d.badge, d.go) }
        PhoneTab(Icons.Default.MoreHoriz, tr("More"), more, 0, onMore)
    }
}

@Composable
private fun RowScope.PhoneTab(icon: ImageVector, label: String, selected: Boolean, badge: Int, onClick: () -> Unit) =
    Column(Modifier.weight(1f).selectable(selected, role = Role.Tab, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (selected) Colors.accent else Color.Transparent))
        TabFace(icon, label, selected, badge, Modifier.fillMaxWidth())
    }

@Composable
internal fun RailFade(modifier: Modifier = Modifier) = Box(modifier.fillMaxHeight().width(RAIL_FADE).background(Brush.horizontalGradient(
    0f to RAIL_INK, 0.59f to RAIL_INK, 0.68f to RAIL_INK.copy(alpha = 0.72f), 0.78f to RAIL_INK.copy(alpha = 0.42f),
    0.88f to RAIL_INK.copy(alpha = 0.16f), 0.95f to RAIL_INK.copy(alpha = 0.04f), 1f to Color.Transparent)))

private val RAIL_FADE = 136.dp
private val RAIL_INK = Color.Black.copy(alpha = 0.93f)

@Composable
internal fun TabletRail(main: List<Dest>, selected: String?, onHome: () -> Unit, modifier: Modifier = Modifier) =
    Column(modifier.width(80.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RailTab(Icons.Default.Home, tr("Home"), selected == "", 0, onHome)
        main.forEach { d -> RailTab(d.icon, d.label, selected == d.label, d.badge, d.go) }
    }

@Composable
private fun RailTab(icon: ImageVector, label: String, selected: Boolean, badge: Int, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)
        .selectable(selected, role = Role.Tab, onClick = onClick)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (selected) Colors.accent else Color.Transparent))
        TabFace(icon, label, selected, badge, Modifier.weight(1f).padding(end = 3.dp))
    }

@Composable
private fun TabFace(icon: ImageVector, label: String, selected: Boolean, badge: Int, modifier: Modifier) {
    val ink = if (selected) Colors.accent else Colors.dim
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 10.dp)) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(24.dp))
            if (badge > 0) Text("$badge", color = Color.Black, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(start = 14.dp).background(Colors.accent).padding(horizontal = 3.dp))
        }
        Text(label.uppercase(), color = ink, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 0.08.em, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp, start = 2.dp, end = 2.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneMoreSheet(items: List<Dest>, onClose: () -> Unit, title: String = tr("More")) = ModalBottomSheet(
    onDismissRequest = onClose, properties = DarkSheet, shape = RectangleShape, containerColor = Color.Black,
    sheetMaxWidth = androidx.compose.ui.unit.Dp.Unspecified, scrimColor = Color.Black.copy(alpha = 0.8f),
    dragHandle = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Colors.accent))
            Box(Modifier.padding(vertical = 10.dp).width(36.dp).height(3.dp).background(block(30)))
        }
    },
) {
    Column(Modifier.widthIn(max = 600.dp).padding(start = 18.dp, end = 18.dp, bottom = 26.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CapsLabel(title, Modifier.padding(bottom = 6.dp), Colors.dim)
        items.forEach { d ->
            Row(Modifier.fillMaxWidth().background(block(6)).clickable { onClose(); d.go() }.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(d.icon, null, tint = Colors.text, modifier = Modifier.size(22.dp))
                Text(d.label, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = Colors.dim, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun PhoneAniListCard(onLogIn: () -> Unit, onDiscover: () -> Unit, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        CapsLabel(tr("AniList"))
        Text(tr("Your shows come from AniList"), color = Colors.text, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(tr("Log in with AniList to see your lists here: Home, Library and Discover follow your AniList list."), color = Colors.dim, fontSize = 15.sp,
            lineHeight = 22.sp, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(tr("Log in with AniList"), onLogIn, primary = true)
            Pill(tr("Discover"), onDiscover)
        }
    }
