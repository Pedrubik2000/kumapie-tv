package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.delay

internal class ContinuePick(val show: Show, val episode: Episode, val anchor: Rect = Rect.Zero, val automatic: Any? = show.poster)

private const val REMOVED_MS = 5_000L

@Composable
internal fun HoldMenu(onMenu: (Rect) -> Unit, content: @Composable (hold: () -> Unit) -> Unit) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(Modifier.onGloballyPositioned { at[0] = it }) {
        content { at[0]?.takeIf { it.isAttached }?.let { onMenu(it.boundsInWindow()) } }
    }
}

private class Above(val a: Rect, val minX: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = a.left.toInt().coerceIn(minX, (windowSize.width - popupContentSize.width).coerceAtLeast(minX))
        val above = a.top.toInt() - popupContentSize.height
        return IntOffset(x, if (above >= 0) above else (a.bottom.toInt() - popupContentSize.height - 24).coerceAtLeast(0))
    }
}

@Composable
internal fun ContinueMenu(p: ContinuePick, wide: Boolean, onOpen: () -> Unit, onRemove: () -> Unit, onClose: () -> Unit, onPicture: () -> Unit = {}, onSeries: (() -> Unit)? = null) {
    val sub = p.episode.number?.let { tr("Episode %d", it) } ?: p.episode.title
    if (!wide) return PhoneMoreSheet(listOfNotNull(Dest(Icons.Default.Info, tr("Open title page"), onOpen), Dest(Icons.Default.Delete, tr("Remove from Continue watching"), onRemove),
        Dest(Icons.Default.Edit, tr("Change picture"), onPicture),
        onSeries?.let { Dest(Icons.Default.Download, tr("Download series"), it) }),
        onClose, p.show.shown + " · " + sub)
    val origin = remember { arrayOf(Offset.Zero) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin[0] = it.positionInWindow() }) {
        clipRect(p.anchor.left - origin[0].x, p.anchor.top - origin[0].y, p.anchor.right - origin[0].x, p.anchor.bottom - origin[0].y, ClipOp.Difference) {
            drawRect(Color.Black.copy(alpha = 0.8f))
        }
    }
    Popup(Above(p.anchor, with(LocalDensity.current) { GUTTER.roundToPx() }), onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        Column(Modifier.width(320.dp).background(Color.Black)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(p.show.shown, color = Colors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(sub, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1)
            }
            MenuRow(Icons.Default.Info, tr("Open title page"), onOpen)
            MenuRow(Icons.Default.Delete, tr("Remove from Continue watching"), onRemove)
            MenuRow(Icons.Default.Edit, tr("Change picture"), onPicture)
            onSeries?.let { MenuRow(Icons.Default.Download, tr("Download series"), it) }
            Box(Modifier.fillMaxWidth().height(2.dp).background(Colors.accent))
        }
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(block(6)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = Colors.text, modifier = Modifier.size(20.dp))
        Text(label, color = Colors.text, fontSize = 15.sp)
    }

@Composable
internal fun RemovedBand(p: ContinuePick, onUndo: () -> Unit, onExpire: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(p) { delay(REMOVED_MS); onExpire() }
    Column(modifier.fillMaxWidth().background(Color.Black)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Colors.accent))
        Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("%s removed from Continue watching", p.show.shown), color = Colors.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(tr("Undo").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 0.08.em,
                modifier = Modifier.clickable(onClick = onUndo).padding(horizontal = 16.dp, vertical = 18.dp))
        }
    }
}
