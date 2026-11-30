package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

@Composable
fun BoxScope.TopNote(text: String?, error: Boolean = text == io.github.pedrubik2000.kumapie.data.notReady(), tail: String? = null) {
    if (text == null) return
    val cut = text.trimEnd().dropLast(1).lastIndexOf(". ") + 1
    val message = if (tail == null && cut > 0) text.substring(0, cut) else text
    val rest = tail ?: if (cut > 0) text.substring(cut).trim() else ""
    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black)) {
        Text(buildAnnotatedString {
            if (error) withStyle(SpanStyle(color = Colors.unknown)) { append("✕  ") }
            append(message)
            if (rest.isNotEmpty()) withStyle(SpanStyle(color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)) { append("  $rest") }
        }, color = Colors.text, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = PAGE_SIDE, vertical = 12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Arcade.accent))
    }
}
