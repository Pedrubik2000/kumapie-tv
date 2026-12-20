package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

@Composable
internal fun OnbCaption(text: String, modifier: Modifier = Modifier) {
    if (text.isNotEmpty()) Text(text, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, letterSpacing = 0.5.sp, modifier = modifier)
}

@Composable
internal fun PageHead(caption: String, title: String, text: String) {
    OnbCaption(caption)
    Text(title, color = Colors.text, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
    if (text.isNotEmpty()) Text(text, color = Glass.dim, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
internal fun OnbCheckRow(checked: Boolean, text: String, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ColourCheck(checked, text, onChange = onChange)
        Text(text, color = Colors.text, fontSize = 14.sp, modifier = Modifier.padding(start = 2.dp))
    }

@Composable
internal fun StepButtons(onContinue: () -> Unit, onLater: (() -> Unit)?, enabled: Boolean = true, label: String = tr("Continue")) = StepBar {
    if (onLater != null) TextCaps(tr("Later"), onLater)
    Pill(label, onContinue, primary = true, enabled = enabled)
}

@OptIn(DelicateCoroutinesApi::class)
@Composable
internal fun WatchingPage(library: Library, caption: String, onContinue: () -> Unit, onLater: () -> Unit) {
    val settings = library.settings
    var colours by remember { mutableStateOf(!settings.plainWords) }
    PageHead(caption, tr("Watching"), "")
    ColourLeft(settings, colours, showDevice = false) {
        colours = it
        settings.plainWords = !it
        if (it) GlobalScope.launch(Dispatchers.IO) { library.refreshWordColours() }
    }
    StepButtons(onContinue, onLater)
}

@Composable
internal fun ReviewPage(library: Library, caption: String, onContinue: () -> Unit, onLater: () -> Unit) {
    val settings = library.settings
    val learning = remember { library.languages.all.filter { it.lang.code in settings.learning() }.ifEmpty { listOf(library.languages.japanese) } }
    PageHead(caption, tr("Review"), tr("Anki: kumapie asks Android for access to AnkiDroid only to read which words your cards already know."))
    ColourRight(library, learning)
    CardsToSection(library)
    StepButtons(onContinue, onLater)
}

@Composable
internal fun ShowsPage(settings: Settings, caption: String, onContinue: () -> Unit) {
    val context = LocalContext.current
    val login by aniListLogins
    val token = remember(login) { settings.anilistToken }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    PageHead(caption, tr("Shows"), tr("Home, Library and Discover come from your AniList anime list."))
    if (token.isNotEmpty()) Text(tr("✓ AniList: %s", settings.anilist), color = Colors.text, fontSize = 15.sp)
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("No AniList account? Make a free one at anilist.co, then log in here."), color = Colors.text, fontSize = 14.sp)
        TextCaps(tr("Open anilist.co"), { open("https://anilist.co/signup") })
        Pill(tr("Log in with AniList"), { open(AniList.loginUrl()) }, primary = true)
        Text(tr("Waiting for you to log in…"), color = Glass.dim, fontSize = 13.sp)
    }
    StepButtons(onContinue, null, enabled = token.isNotEmpty())
}
