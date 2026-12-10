package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.RectangleShape
import io.github.pedrubik2000.kumapie.ui.block
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun DiscoverHero(library: Library, f: Found, row: String, onOpen: () -> Unit) {
    Column((if (wide()) Modifier else Modifier.statusBarsPadding()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).fillMaxWidth(if (wide()) 0.55f else 1f)) {
        CapsLabel(tr(row))
        if (f.logo.isNotEmpty()) TitleLogo(f)
        else Text(f.shownName, color = Color.White, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(f.line, color = Colors.text, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(f.description.replace(Regex("""\s+"""), " "), color = Colors.dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill(tr("Watch"), onOpen, primary = true, icon = Icons.Default.PlayArrow)
        }
    }
}

@Composable
private fun backdropOf(library: Library, f: Found): String {
    val context = LocalContext.current
    var big by remember(f.id) { mutableStateOf(Backdrops.saved(context, f.id)) }
    LaunchedEffect(f.id) { if (big == null) big = Backdrops.get(context, library.discovery, f.type, f.id) }
    return big ?: f.background.ifEmpty { f.poster }
}

@Composable
internal fun DiscoverBanner(library: Library, f: Found, row: String, onOpen: () -> Unit) {
    val art = backdropOf(library, f)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tall = maxWidth * 9 / 16
        Box(Modifier.fillMaxWidth().height(tall)) {
            AsyncImage(art, null, contentScale = ContentScale.Crop, alignment = androidx.compose.ui.Alignment.TopCenter, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Colors.background)))
        }
        Box(Modifier.padding(top = tall * 0.5f)) { DiscoverHero(library, f, row, onOpen) }
    }
}

@Composable
internal fun BoxScope.DiscoverBackdrop(library: Library, f: Found) {
    val art = backdropOf(library, f)
    Box(Modifier.fillMaxWidth().then(if (wide()) Modifier.fillMaxHeight() else Modifier.height(380.dp))) {
        AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Colors.background, 0.6f to Colors.background.copy(alpha = 0.55f), 1f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.75f to Colors.background)))
    }
}

@Composable
internal fun DiscoverSearch(query: String, onChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier) =
    TextField(query, onChange, singleLine = true, placeholder = { Text(tr("Search")) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        shape = RectangleShape, leadingIcon = { Icon(Icons.Default.Search, null) },
        colors = TextFieldDefaults.colors(unfocusedContainerColor = block(8).compositeOver(Color.Black), focusedContainerColor = block(14).compositeOver(Color.Black),
            unfocusedIndicatorColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, cursorColor = Colors.accent,
            focusedTextColor = Colors.text, unfocusedTextColor = Colors.text, focusedPlaceholderColor = Colors.dim, unfocusedPlaceholderColor = Colors.dim,
            focusedLeadingIconColor = Colors.dim, unfocusedLeadingIconColor = Colors.dim),
        modifier = modifier)
