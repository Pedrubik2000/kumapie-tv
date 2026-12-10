package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

fun shot(args: Array<String>) = runBlocking {
    Look.apply()
    System.setProperty("kumapie.shot", "1")
    val out = File(args[0]).apply { mkdirs() }
    val api = Api(SERVER, "pedro")
    val settings = Settings(android.content.Context())
    val shows = api.shows().filter { it.lang == "ja" }
    val title = shows.filter { it.episodes.isNotEmpty() }.maxByOrNull { s -> s.episodes.maxOf { it.resumedAt } } ?: error("no Japanese show with episodes")
    val going = api.going().take(1)
    val screens = listOf("home" to Screen.Tabbed(Tab.HOME), "library" to Screen.Tabbed(Tab.LIBRARY), "review" to Screen.Tabbed(Tab.REVIEW), "stats" to Screen.Tabbed(Tab.STATS), "discover" to Screen.Tabbed(Tab.DISCOVER), "settings" to Screen.Tabbed(Tab.SETTINGS), "title" to Screen.Title(title.id, Tab.LIBRARY),
        "player" to Screen.Playing(title.id, title.episodes.first(), Screen.Tabbed(Tab.HOME))) +
        going.flatMap { (sh, e) -> listOf("stream-title" to Screen.StreamTitle(sh.found(), Tab.HOME),
            "stream-player" to Screen.Stream(StreamPick(sh.found(), e.id, pickName(sh.title, e.number), e.ready), Screen.Tabbed(Tab.HOME))) }
    val pages: List<Triple<String, Int, @Composable () -> Unit>> = screens.map { (name, screen) ->
        Triple(name, when (screen) { is Screen.Stream -> 1500; is Screen.Tabbed -> 250; else -> 160 }) @Composable { App(screen) }
    } + listOf<Pair<String, @Composable () -> Unit>>(
        "finish" to { FinishScreen(settings, going.firstOrNull()?.first?.found()?.id, "Episode 4 finished", {}, {}) },
        "subtitle-style" to { SubtitleStylePage(settings) {} },
        "word-colouring" to { WordColouringPage(settings) {} },
    ).map { (name, page) -> Triple(name, 160) @Composable { Box(Modifier.fillMaxSize().background(Color.Black)) { page() } } }
    for ((name, frames, page) in pages.filter { if (args.size < 2) it.first != "stream-player" else it.first in args.drop(1) }) {
        val scene = ImageComposeScene(2560, 1440, Density(1f)) { page() }
        var t = 0L
        repeat(frames) { scene.render(t); t += 100_000_000; Thread.sleep(100) }
        File(out, "desktop-$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
}
