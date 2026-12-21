package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import io.github.pedrubik2000.kumapie.data.AnimeLink
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException

internal object LinkScheme {
    private const val KEY = """Software\Classes\kumapie"""

    fun command(exe: String) = "\"$exe\" \"%1\""

    fun register() {
        val exe = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("kumapie.exe", ignoreCase = true) } ?: return
        runCatching {
            Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, """$KEY\shell\open\command""")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, KEY, "", "URL:kumapie")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, KEY, "URL Protocol", "")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, """$KEY\shell\open\command""", "", command(exe))
        }.onFailure { android.util.Log.w("kumapie", "link scheme: $it") }
    }
}

@Composable
internal fun LinkedAnime(settings: Settings, id: Int, onFound: (Found) -> Unit, onBack: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var said by remember { mutableStateOf("") }
    var retry by remember { mutableStateOf(false) }
    LaunchedEffect(id, attempt) {
        said = tr("Opening the anime…")
        retry = false
        try {
            AnimeLink.anime(id, settings.prefs, settings.anilist)?.found()?.let(onFound) ?: run { said = tr("kumapie has no page for this anime yet") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("kumapie", "anime link $id: $e")
            said = tr("Couldn't open this anime. Is this device online?")
            retry = true
        }
    }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Line(said, Look.body.copy(fontSize = 18.sp), maxLines = 3)
        if (retry) Button(tr("Try again"), primary = true) { attempt++ }
        Button(tr("Back"), onClick = onBack)
    }
}
