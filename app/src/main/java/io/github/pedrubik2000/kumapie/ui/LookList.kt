package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text

private val ON_ACCENT = Color.Black.copy(alpha = 0.75f)
private val BLACK_TRACK = Color.Black.copy(alpha = 0.16f)
private val WARN_ON_ACCENT = Color(0xFF7A0B0B)

@Composable
internal fun LookRow(index: Int, title: String, meta: String, state: String?, modifier: Modifier = Modifier, warn: String? = null, extra: String? = null,
                     progress: Float? = null, number: Int = index + 1, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    val quiet = if (focused) ON_ACCENT else Colors.dim
    Card(scale = noGrow(), onClick = onClick, onLongClick = onLongClick, shape = arcadeCardShape(RowSlab), border = CardDefaults.border(), colors = arcadeCardColors(),
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }) {
        Row(Modifier.fillMaxWidth().background(if (focused) Arcade.accent else if (index % 2 == 0) block(6) else Color.Transparent).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("%02d".format(number), color = if (focused) Color.Black else Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.width(40.dp).clearAndSetSemantics {})
            Column(Modifier.weight(1f)) {
                Text(title, color = ink, fontSize = 16.sp, style = Arcade.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (meta.isNotEmpty() || warn != null) Text(buildAnnotatedString {
                    append(meta)
                    if (warn != null) withStyle(SpanStyle(color = if (focused) WARN_ON_ACCENT else Colors.unknown)) { append(if (meta.isEmpty()) warn else " · $warn") }
                }, color = quiet, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                if (!extra.isNullOrEmpty()) Text(extra, color = quiet, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress != null && !focused) ProgressBar(progress, Modifier.fillMaxWidth(0.4f).padding(top = 4.dp))
                if (progress != null && focused) Box(Modifier.fillMaxWidth(0.4f).padding(top = 4.dp).height(4.dp).background(BLACK_TRACK)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(Color.Black))
                }
            }
            if (!state.isNullOrEmpty()) Text(state, color = quiet, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

internal fun showsEpisodeTitle(blur: Boolean, watched: Boolean): Boolean = !blur || watched
