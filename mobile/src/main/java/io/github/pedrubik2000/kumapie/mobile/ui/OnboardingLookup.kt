package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.player.AppScope
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.OnboardingDicts
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

private val fetching = AtomicBoolean(false)
private val splitting = AtomicBoolean(false)

@Composable
internal fun LookupPage(caption: String, onContinue: () -> Unit) {
    val context = LocalContext.current
    PageHead(caption, tr("Looking up words"), tr("Two downloads, once: the Japanese dictionaries (meanings, about 33 MB) and the word splitter (about 80 MB). You can go on once both are on their way."))
    val dicts = remember { YomitanDictionaries.get(context.applicationContext) }
    val noEngine = remember { io.github.pedrubik2000.kumapie.lang.dictionaryEngineError() }
    val installed by dicts.all.collectAsState()
    val ready = installed.let { dicts.of(Lang.JAPANESE).isNotEmpty() }
    val taking by OnboardingDicts.state.collectAsState()
    val copying = taking?.takeIf { !it.failed } != null
    var started by remember { mutableStateOf(noEngine != null || ready) }
    var dictSaid by remember { mutableStateOf("") }
    LaunchedEffect(taking?.failed) {
        if (noEngine == null && !ready && !copying) {
            started = true
            if (fetching.compareAndSet(false, true)) AppScope.launch {
                runCatching { dicts.installRecommended(Lang.JAPANESE) { dictSaid = it } }
                    .onSuccess { dictSaid = if (dicts.of(Lang.JAPANESE).isNotEmpty()) "" else it.joinToString("\n") }
                    .onFailure { dictSaid = it.message ?: it.toString() }
                fetching.set(false)
            }
        }
    }
    val model = remember { JapaneseModel(context.applicationContext) }
    var modelStarted by remember { mutableStateOf(model.isReady) }
    LaunchedEffect(Unit) {
        if (!model.isReady) { modelStarted = true; if (splitting.compareAndSet(false, true)) AppScope.launch { runCatching { model.download() }; splitting.set(false) } }
    }
    val modelState by remember { model.state() }.collectAsState(initial = null)
    val dictLine = noEngine?.let { tr("Dictionaries can't run on this device: %s", it) }
        ?: if (ready) tr("✓ ready") else dictSaid.ifEmpty { tr("Starting…") }
    Text(tr("Dictionaries: %s", dictLine), color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().background(block(6)).padding(14.dp))
    taking?.let { Text(it.line, color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(14.dp)) }
    Text(tr("Word splitter: %s", modelState ?: if (model.isReady) tr("✓ ready") else tr("Starting…")), color = Colors.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(14.dp))
    StepButtons(onContinue, null, enabled = (ready || started || copying) && (modelStarted || model.isReady))
}
