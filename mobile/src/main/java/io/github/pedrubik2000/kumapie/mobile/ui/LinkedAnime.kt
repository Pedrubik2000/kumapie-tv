package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.AnimeLink
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.found
import kotlinx.coroutines.CancellationException

@Composable
internal fun LinkedAnime(settings: Settings, id: Int, onFound: (Found) -> Unit, onBack: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var said by remember { mutableStateOf("") }
    var retry by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    LaunchedEffect(id, attempt) {
        said = tr("Opening the anime…")
        retry = false
        try {
            AnimeLink.anime(id, settings.prefs, settings.anilist)?.let { onFound(it.found()) } ?: run { said = tr("kumapie has no page for this anime yet") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("kumapie", "anime link $id: $e")
            said = tr("Couldn't open this anime. Is this device online?")
            retry = true
        }
    }
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(said, color = Colors.text, textAlign = TextAlign.Center)
        if (retry) LookButton(onClick = { attempt++ }, primary = true) { Text(tr("Try again")) }
        LookButton(onClick = onBack) { Text(tr("Back")) }
    }
}
