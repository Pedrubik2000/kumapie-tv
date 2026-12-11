package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.local.CopyWorker
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun DeviceBadge(name: String, modifier: Modifier = Modifier) =
    Text(name.uppercase(), color = Color.White, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.06.em, maxLines = 1,
        modifier = modifier.background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp))

@Composable
internal fun ShareStrip(id: String, onPlay: () -> Unit, onCopy: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val at by remember(id) { CopyWorker.progress(context, id) }.collectAsState(null)
    var was by remember(id) { mutableStateOf(false) }
    LaunchedEffect(at) { if (at != null) was = true else if (was) { was = false; onDone() } }
    Column(modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StripButton("▶ " + tr("Play"), onPlay)
            if (at == null) StripButton("↓ " + tr("Copy"), onCopy) else StripButton(tr("Cancel")) { CopyWorker.cancel(context, id) }
        }
        at?.let { ProgressBar(it, Modifier.fillMaxWidth().height(2.dp)) }
    }
}

@Composable
private fun StripButton(label: String, onClick: () -> Unit) =
    Text(label.uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.08.em, maxLines = 1,
        modifier = Modifier.background(block(14)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
