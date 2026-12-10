package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts

@Composable
internal fun DiscoverHeader(onBack: () -> Unit) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = 18.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Colors.text) }
        Text(tr("Discover").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = 0.14.em)
    }

@Composable
internal fun RowTitle(text: String) =
    Text(text.uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontSize = 14.sp, letterSpacing = 0.14.em,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp))

@Composable
internal fun PosterCard(f: Found, modifier: Modifier, named: Boolean = true, onClick: () -> Unit) = Column(modifier.clickable(onClick = onClick)) {
    AsyncImage(f.poster, f.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(block6()))
    if (named) Text(f.shownName, color = Colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    Text(f.year, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, modifier = if (named) Modifier else Modifier.padding(top = 6.dp))
}

@Composable
internal fun NothingFound(text: String, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 32.dp)) {
    CapsLabel(text, color = Colors.text)
}

private fun block6() = io.github.pedrubik2000.kumapie.ui.block(6)
