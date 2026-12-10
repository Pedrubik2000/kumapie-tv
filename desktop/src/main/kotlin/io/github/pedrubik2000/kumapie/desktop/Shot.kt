package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.pedrubik2000.kumapie.data.Api
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

fun shot(args: Array<String>) = runBlocking {
    Look.apply()
    System.setProperty("kumapie.shot", "1")
    val out = File(args[0]).apply { mkdirs() }
    val shows = Api(SERVER, "pedro").shows().filter { it.lang == "ja" }
    val title = shows.filter { it.episodes.isNotEmpty() }.maxByOrNull { s -> s.episodes.maxOf { it.resumedAt } } ?: error("no Japanese show with episodes")
    val screens = listOf("home" to Screen.Tabbed(Tab.HOME), "library" to Screen.Tabbed(Tab.LIBRARY), "title" to Screen.Title(title.id, Tab.LIBRARY),
        "player" to Screen.Playing(title.id, title.episodes.first(), Screen.Tabbed(Tab.HOME)))
    for ((name, screen) in screens) {
        val scene = ImageComposeScene(1600, 900, Density(1f)) { App(screen) }
        var t = 0L
        repeat(if (screen is Screen.Playing) 120 else 40) { scene.render(t); t += 100_000_000; Thread.sleep(100) }
        File(out, "desktop-$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
}
