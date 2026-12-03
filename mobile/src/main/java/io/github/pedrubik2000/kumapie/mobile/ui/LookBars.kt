package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts

/** Phone screen header of the look: optional back arrow, caps mono title, a mono line on the right. */
@Composable
internal fun LookTopBar(title: String, onBack: (() -> Unit)? = null, trailing: String = "") =
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = if (onBack == null) 18.dp else 6.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Colors.text) }
        Text(title.uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 16.sp, letterSpacing = 0.14.em,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp))
        if (trailing.isNotEmpty()) Text(trailing, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
    }

/** A coloured square rating button, black caps text. */
@Composable
internal fun RateButton(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.height(44.dp).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label.uppercase(), color = Color.Black, fontSize = 13.sp, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, letterSpacing = 0.08.em, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
