package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardStorage
import io.github.pedrubik2000.kumapie.lang.cardCount
import io.github.pedrubik2000.kumapie.lang.line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CardStorageRows(settings: Settings) {
    if (settings.server.isNotEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val known = remember { tvLanguages(context, settings).of(Lang.JAPANESE).known }
    var sizes by remember { mutableStateOf<CardStorage.Sizes?>(null) }
    var armed by remember { mutableStateOf<Boolean?>(null) }
    var status by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { sizes = withContext(Dispatchers.IO) { CardStorage.sizes(context, known) } }
    val s = sizes ?: return
    fun press(onlyKnown: Boolean) {
        if (busy) return
        if (armed != onlyKnown) { armed = onlyKnown; return }
        armed = null
        busy = true
        status = tr("Syncing first…")
        scope.launch {
            status = CardStorage.remove(context, known, onlyKnown).fold({ tr("Removed: %s.", cardCount(it)) }, { tr("Not removed: %s", it.message) })
            busy = false
            tick++
        }
    }
    SetHeading(tr("Storage"))
    SetStatus(s.line())
    ActionRow(tr("Remove known cards"), tr("%s marked Known. Reviews and colours stay.", cardCount(s.known)),
        if (armed == true) tr("Yes, remove %d", s.known) else tr("Remove")) { press(true) }
    ActionRow(tr("Remove all cards"), tr("%s. Reviews and colours stay.", cardCount(s.cards)),
        if (armed == false) tr("Yes, remove %d", s.cards) else tr("Remove")) { press(false) }
    if (status.isNotEmpty()) SetStatus(status)
}
