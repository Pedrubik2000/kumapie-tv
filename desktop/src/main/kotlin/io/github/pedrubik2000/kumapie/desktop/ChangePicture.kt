package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr

internal var pictureVersion by mutableIntStateOf(0)
    private set

private fun label(choice: Backdrops.Choice) = when (choice.kind) {
    "auto" -> tr("Automatic")
    "kitsu" -> tr("Kitsu cover")
    "backdrop" -> tr("Backdrop")
    "anilist" -> tr("AniList banner")
    else -> tr("Episode %s", choice.episode.toString())
}

internal fun pictureChoices(found: List<Backdrops.Choice>, fallback: String): List<Backdrops.Choice> {
    val auto = found.firstOrNull { it.kind == "backdrop" } ?: found.firstOrNull { it.kind == "kitsu" }
    return listOf(Backdrops.Choice("auto", auto?.url ?: fallback)) + found.distinctBy { it.url }
}

@Composable
internal fun ChangePicture(show: Show, episode: Episode, api: Discovery, close: () -> Unit) {
    val context = remember { Context() }
    val id = show.id
    val chosen = remember(id) { Backdrops.chosen(context, id) }
    var choices by remember(id) { mutableStateOf(emptyList<Backdrops.Choice>()) }
    var at by remember(id) { mutableIntStateOf(0) }
    val inUse = choices.indexOfFirst { it.kind != "auto" && it.url == chosen }.coerceAtLeast(0)
    LaunchedEffect(id) {
        val type = if (id == episode.id) "movie" else "series"
        val tmdb = Logos.backdrop(context, id)?.let { Backdrops.Choice("backdrop", it) }
        val found = runCatching { Backdrops.choices(context, api, type, id) }.getOrDefault(emptyList())
        choices = pictureChoices(listOfNotNull(tmdb) + found, show.poster)
        at = choices.indexOfFirst { it.kind != "auto" && it.url == chosen }.coerceAtLeast(0)
    }
    Popup(alignment = Alignment.Center, onDismissRequest = close, properties = PopupProperties(focusable = true)) {
        Column(Modifier.width(520.dp).background(Color.Black).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Caps(tr("Change picture"), color = Look.accent)
            Line(show.shown, Look.body)
            val current = choices.getOrNull(at)
            if (current == null) Line(tr("Loading pictures…"), Look.mono)
            else {
                UrlImage(current.url, Modifier.fillMaxWidth().aspectRatio(16f / 9f), Alignment.TopCenter)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button("◀") { at = (at + choices.size - 1) % choices.size }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Line(label(current) + " · " + tr("%1\$s of %2\$s", (at + 1).toString(), choices.size.toString()), Look.body)
                        Line(tr("In use: %s", label(choices[inUse])), Look.mono)
                    }
                    Button("▶") { at = (at + 1) % choices.size }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current != null) Button(tr("Use this"), primary = true) {
                    Backdrops.choose(context, id, current.url.takeUnless { current.kind == "auto" })
                    pictureVersion++
                    close()
                }
                Button(tr("Cancel"), onClick = close)
            }
        }
    }
}
