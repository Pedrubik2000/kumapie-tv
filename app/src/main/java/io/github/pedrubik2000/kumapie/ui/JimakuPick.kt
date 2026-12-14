package io.github.pedrubik2000.kumapie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.JimakuFix
import kotlinx.coroutines.launch

@Composable
fun JimakuPick(fix: JimakuFix, reason: String?, onReason: (String?) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val files = fix.files
    var search by remember { mutableStateOf(false) }
    if (search) {
        JimakuSearch(fix, onBack = { search = false })
        return
    }
    BackHandler(enabled = files != null) { fix.close() }
    LaunchedEffect(files == null) { first.requestFocus() }
    Column(modifier.widthIn(max = 720.dp).background(Color(0xE6000000)).padding(24.dp)) {
        Text(reason.orEmpty(), color = Colors.text, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
        if (files == null) {
            OptionRow(tr("Try again"), null, { scope.launch { onReason(fix.retry()) } }, modifier = Modifier.focusRequester(first))
            OptionRow(tr("Pick a subtitle"), null, { scope.launch { onReason(fix.open()) } })
            OptionRow(tr("Search Jimaku…"), null, { search = true })
        } else Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            files.forEachIndexed { i, f -> OptionRow(f.first, null, { scope.launch { onReason(fix.pick(f)) } }, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier) }
        }
    }
}
