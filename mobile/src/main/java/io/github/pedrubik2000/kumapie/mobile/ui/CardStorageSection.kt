package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardStorage
import io.github.pedrubik2000.kumapie.lang.cardCount
import io.github.pedrubik2000.kumapie.lang.line
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CardStorageSection(library: Library) {
    if (library.settings.server.isNotEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val known = remember { library.languages.of(Lang.JAPANESE).known }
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
    Text(s.line(), fontSize = 15.sp, color = Colors.dim)
    LookButton(onClick = { press(true) }) { CapsText(if (armed == true) tr("Yes, remove %d", s.known) else tr("Remove known cards (%d)", s.known)) }
    LookButton(onClick = { press(false) }) { CapsText(if (armed == false) tr("Yes, remove %d", s.cards) else tr("Remove all cards (%d)", s.cards)) }
    Text(tr("Reviews and colours stay."), fontSize = 14.sp, color = Colors.dim)
    if (status.isNotEmpty()) Text(status, fontSize = 14.sp, color = Colors.dim)
}
