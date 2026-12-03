package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.update.Updater
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.launch

/** "Version X is out": Update downloads it and hands it to Android's installer; Later closes. */
@Composable
fun UpdateDialog(release: Updater.Release, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf("") }

    fun update() { scope.launch { // shared with the TV (Updater.update)
        Updater.update(context, release, tr("Allow kumapie to install apps on the page that opened, then tap Update again."),
            { progress = it }, { message = it }) }
    }

    LookDialog(tr("kumapie %s is out", release.version), onClose, body = {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("You have %s.", BuildConfig.VERSION_NAME), color = Colors.dim, fontSize = 14.sp)
            if (release.notes.isNotBlank()) Text(release.notes.take(800), color = Colors.text, fontSize = 14.sp)
            if (progress >= 0f) ProgressBar(progress, Modifier.fillMaxWidth().height(2.dp))
            if (message.isNotEmpty()) Text(message, color = Colors.dim, fontSize = 14.sp)
        }
    }, buttons = {
        Pill(tr("Later"), onClose)
        Pill(tr("Update"), ::update, primary = true)
    })
}

/**
 * The no-panel dialog (DESIGN.md): a black band under one accent line: title and a scrolling body on the left, buttons
 * right-aligned below, wrapping when they don't fit (secondary first, the primary last). While [busy] the sheet refuses to hide, as SubReportDialog does.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LookDialog(title: String?, onDismiss: () -> Unit, busy: Boolean = false, body: @Composable ColumnScope.() -> Unit,
                        buttons: @Composable () -> Unit) {
    val busyNow by rememberUpdatedState(busy)
    LookSheet({ if (!busyNow) onDismiss() }, rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !busyNow })) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = body)
            FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp, Alignment.End), Arrangement.spacedBy(6.dp)) { buttons() }
        }
    }
}
