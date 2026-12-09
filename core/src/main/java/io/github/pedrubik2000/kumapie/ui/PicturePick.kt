package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr

object PicturePreview {
    var shown by mutableStateOf<Pair<String, String>?>(null)
    var version by mutableIntStateOf(0)
    fun of(id: String?): String? = shown?.takeIf { it.first == id }?.second
}

private const val AUTO = "auto"

fun pictureLabel(c: Backdrops.Choice): String = when (c.kind) {
    AUTO -> tr("Automatic")
    "kitsu" -> tr("Kitsu cover")
    "backdrop" -> tr("Backdrop")
    "anilist" -> tr("AniList banner")
    else -> tr("Episode %s", c.episode.toString())
}

fun withAutomatic(found: List<Backdrops.Choice>): List<Backdrops.Choice> =
    listOf(Backdrops.Choice(AUTO, (found.firstOrNull { it.kind == "backdrop" } ?: found.firstOrNull { it.kind == "kitsu" })?.url.orEmpty())) + found

fun inUse(all: List<Backdrops.Choice>, chosen: String?): Int =
    chosen?.let { c -> all.indexOfFirst { it.kind != AUTO && it.url == c } }?.takeIf { it > 0 } ?: 0

class PicturePick(val show: Show, private val chosen: String?) {
    var all by mutableStateOf<List<Backdrops.Choice>?>(null)
    var at by mutableIntStateOf(0)
    val current get() = all?.getOrNull(at)
    val inUseLabel get() = all?.let { pictureLabel(it[inUse(it, chosen)]) }

    fun step(by: Int) {
        val n = all?.size ?: return
        if (n > 0) at = (at + by + n) % n
    }

    fun save(context: android.content.Context) {
        val c = current ?: return
        Backdrops.choose(context, show.id, c.url.takeIf { c.kind != AUTO })
        PicturePreview.version++
    }

    internal fun loaded(found: List<Backdrops.Choice>) = withAutomatic(found).let { all = it; at = inUse(it, chosen) }
}

@Composable
fun rememberPicturePick(show: Show, episode: Episode, api: Discovery): PicturePick {
    val context = LocalContext.current
    val pick = remember(show.id) { PicturePick(show, Backdrops.chosen(context, show.id)) }
    LaunchedEffect(show.id) {
        val tmdb = Logos.backdrop(context, show.id)?.let { listOf(Backdrops.Choice("backdrop", it)) }.orEmpty()
        pick.loaded((tmdb + runCatching { Backdrops.choices(context, api, if (episode.id == show.id) "movie" else "series", show.id) }.getOrDefault(emptyList())).distinctBy { it.url })
    }
    val current = pick.current
    LaunchedEffect(current) { PicturePreview.shown = current?.url?.takeIf { it.isNotEmpty() }?.let { show.id to it } }
    DisposableEffect(Unit) { onDispose { PicturePreview.shown = null } }
    return pick
}
