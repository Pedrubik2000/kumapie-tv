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
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LinelessCards(library: Library) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tick) { count = withContext(Dispatchers.IO) { CardStorage.linelessCount(context) } }
    status?.let { Text(it, fontSize = 13.sp, color = Colors.dim) }
    if (count == 0) return
    Text(if (count == 1) tr("%s has no line audio or picture, so it won't come up in Review.", cardCount(1)) else tr("%s from Hachidori have no line audio or picture, so they won't come up in Review.", cardCount(count)), fontSize = 13.sp, color = Colors.dim)
    LookButton(onClick = {
        scope.launch {
            val known = library.languages.of(Lang.JAPANESE).known
            status = CardStorage.remove(context, known, false, CardStorage::lineless).fold({ tr("Removed: %s.", cardCount(it)) }, { tr("Not removed: %s", it.message) })
            tick++
        }
    }) { CapsText(tr("Remove them")) }
}
