package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.JimakuFix
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch

@Composable
fun JimakuPanel(fix: JimakuFix, reason: String?, onReason: (String?) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val files = fix.files
    var searching by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier.widthIn(max = 420.dp).background(androidx.compose.ui.graphics.Color(0xE6000000)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(reason.orEmpty(), color = Colors.text, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (searching) JimakuSearchList(fix, onReason) { searching = false }
        else if (files == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("Try again"), { scope.launch { onReason(fix.retry()) } }, Modifier.weight(1f), enabled = !fix.busy)
                Pill(tr("Pick a subtitle"), { scope.launch { onReason(fix.open()) } }, Modifier.weight(1f), primary = true, enabled = !fix.busy)
            }
            Pill(tr("Search Jimaku…"), { searching = true }, Modifier.fillMaxWidth(), enabled = !fix.busy)
        } else {
            LazyColumn(Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(files) { f ->
                    Text(f.first, color = Colors.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().background(block(8)).clickable(enabled = !fix.busy) { scope.launch { onReason(fix.pick(f)) } }.padding(12.dp))
                }
            }
            Pill(tr("Cancel"), { fix.close() }, Modifier.fillMaxWidth())
        }
    }
}
