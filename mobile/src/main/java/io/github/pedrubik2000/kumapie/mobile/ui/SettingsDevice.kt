package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SetupCheck
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.BuildConfig
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.launch

const val ISSUES = "https://github.com/Pedrubik2000/kumapie-tv/issues"

@Composable
internal fun DeviceSection(library: Library, onUpdate: (Updater.Release) -> Unit) {
    Part("Language and look")
    MenuLanguage(library.settings)
    AccentPicker(library.settings)
    val cardsTo = rememberCardsTo(library)
    if (!cardsTo) { Part("Storage"); CardStorageSection(library) }
    Part("Phone and tablet")
    ChargingSwitch()
    LookGap(Modifier.padding(top = 14.dp))
    UpdateButtons(onUpdate)
    RunSetupAgain(library.settings)
    CheckSetupSection(library.settings)
    LookGap(Modifier.padding(top = 8.dp))
    DeviceFileSection(library)
    Text(tr("Version %s", BuildConfig.VERSION_NAME), color = Colors.dim, fontSize = 12.sp, fontFamily = LookFonts.mono, modifier = Modifier.padding(top = 12.dp))
}

@Composable
internal fun MenuLanguage(settings: Settings) {
    val context = LocalContext.current
    CapsLabel(tr("Menu language"), Modifier, Colors.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf("" to tr("Phone's language"), "en" to "English", "es" to "Español").forEach { (code, label) ->
            LookChip(selected = settings.menuLanguage == code, label = { Text(label) }, onClick = {
                settings.menuLanguage = code
                (context as? android.app.Activity)?.recreate()
            })
        }
    }
}

@Composable
private fun UpdateButtons(onUpdate: (Updater.Release) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    LookButton(onClick = {
        message = tr("Looking for updates…")
        scope.launch {
            runCatching { Updater.newer() }
                .onSuccess { r -> if (r == null) message = tr("This is the newest version.") else { message = ""; onUpdate(r) } }
                .onFailure { message = tr("Couldn't check: %s", it.message) }
        }
    }) { CapsText(tr("Check for a new kumapie version")) }
    if (message.isNotEmpty()) Text(message, color = Colors.dim, fontSize = 14.sp)
    LookButton(onClick = {
        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(ISSUES))) }
    }) { CapsText(tr("Report a bug or share an idea")) }
}

@Composable
private fun CheckSetupSection(settings: Settings) {
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<SetupCheck.Line>?>(null) }
    var checking by remember { mutableStateOf(false) }
    LookButton(onClick = { if (!checking) { checking = true; scope.launch { lines = SetupCheck.run(settings); checking = false } } }) {
        CapsText(if (checking) tr("Checking…") else tr("Check setup"))
    }
    lines?.forEach { l ->
        val (mark, colour) = when (l.verdict) {
            SetupCheck.Verdict.OK -> "✓" to Colors.due
            SetupCheck.Verdict.WARN -> "!" to Colors.levelOne
            SetupCheck.Verdict.FAIL -> "✗" to Colors.unknown
        }
        Row {
            Text(mark, color = colour, fontSize = 15.sp, modifier = Modifier.width(22.dp))
            Column {
                Text(l.what, fontSize = 15.sp)
                Text(l.say, fontSize = 13.sp, color = if (l.verdict == SetupCheck.Verdict.OK) Colors.dim else colour)
            }
        }
    }
}

@Composable
private fun RunSetupAgain(settings: Settings) {
    LookButton(onClick = { SetupAgain.start(settings.prefs, io.github.pedrubik2000.kumapie.lang.DeviceSync.with(settings)?.name.orEmpty()) }) { CapsText(tr("Run setup again")) }
    Text(tr("Opens the setup with what you have now. Nothing is reset or unpaired."), color = Colors.dim, fontSize = 13.sp)
}
