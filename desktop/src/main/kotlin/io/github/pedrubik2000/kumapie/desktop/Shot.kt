package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.RdAuth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.newProfile
import io.github.pedrubik2000.kumapie.lang.profiles
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

private const val LINKED_SAMPLE = 154587

fun shot(args: Array<String>) = runBlocking {
    if (System.getenv("KUMAPIE_TEST_APPDATA").isNullOrBlank()) return@runBlocking println("--shots writes settings: set KUMAPIE_TEST_APPDATA to a scratch folder first")
    Look.apply()
    System.setProperty("kumapie.shot", "1")
    val out = File(args[0]).apply { mkdirs() }
    val settings = Settings(android.content.Context())
    val addons = Addons(settings.addons, settings.prefs)
    val going = addons.going().take(1)
    val found = going.firstOrNull()?.first?.found() ?: addons.saved().firstOrNull() ?: AniListLists.cached(settings.prefs, settings.anilist).firstNotNullOfOrNull { it.found() }
    val screens = listOf("home" to Screen.Tabbed(Tab.HOME), "library" to Screen.Tabbed(Tab.LIBRARY), "review" to Screen.Tabbed(Tab.REVIEW), "stats" to Screen.Tabbed(Tab.STATS), "discover" to Screen.Tabbed(Tab.DISCOVER), "settings" to Screen.Tabbed(Tab.SETTINGS)) +
        ("linked" to Screen.Linked(LINKED_SAMPLE)) +
        listOfNotNull(found?.let { "title" to Screen.StreamTitle(it, Tab.HOME) }) +
        going.map { (sh, e) -> "player" to Screen.Stream(StreamPick(sh.found(), e.id, pickName(sh.title, e.number)), Screen.Tabbed(Tab.HOME)) }
    if (!settings.prefs.contains(Settings.TORRENTS)) settings.streamTorrents(true)
    val demo = File(out, "demo-videos").apply { File(this, "Frieren").mkdirs(); (1..3).forEach { File(this, "Frieren/Frieren - 0$it.mkv").writeText("x") } }
    val sample = found ?: io.github.pedrubik2000.kumapie.data.Found("kitsu:1", "series", "Death Note", "", "")
    val pages: List<Triple<String, Int, @Composable () -> Unit>> = screens.map { (name, screen) ->
        Triple(name, when (screen) { is Screen.Stream -> 1500; is Screen.Tabbed, is Screen.Linked -> 250; else -> 160 }) @Composable { App(screen) }
    } + listOf<Pair<String, @Composable () -> Unit>>(
        "finish" to { found?.let { FinishScreen(settings, it.id, "Episode 4 finished", {}, {}, {}) } },
        "wait-steps" to { WaitScreen(sample, 1, remember { Wait(listOf(Stage.SOURCES, Stage.SUBS, Stage.WORDS)).apply {
            detail[Stage.SOURCES] = "Death.Note.S01E01.1080p.mkv"; reach(Stage.TORRENT); torrentStep("Downloading 34% · 6.2 MB/s · 41 peers")
            note = "No Real-Debrid copy of this episode, so it plays from the torrent."
        } }, {}, null) },
        "wait-error" to { WaitScreen(sample, 1, remember { Wait(listOf(Stage.SOURCES, Stage.SUBS, Stage.WORDS)).apply {
            detail[Stage.SOURCES] = "Death.Note.S01E01.1080p.mkv"; reach(Stage.TORRENT); torrentStep("Downloading 100% · 6.2 MB/s · 41 peers"); reach(Stage.SUBS, "0 lines"); failed = Stage.SUBS
        } }, {}, { SubsProblem(settings, StreamPick(sample, "x:1", "Death Note 1"), "Death Note", "", "Jimaku has no Japanese subtitles for Death Note episode 1", {}, {}, {}, {}) }) },
        "dictionaries" to { Box(Modifier.fillMaxSize().padding(48.dp)) { Column(Modifier.widthIn(max = 900.dp)) { DictionariesPage {} } } },
        "dict-profiles" to { remember { PcDicts.yomitan.let { if (it.profiles().size < 2) it.newProfile("Anime") } }; Box(Modifier.fillMaxSize().padding(48.dp)) { Column(Modifier.widthIn(max = 900.dp)) { DictionariesPage {} } } },
        "update-banner" to { remember { PcUpdate.tag = "desktop-1.0.62" }; Box(Modifier.fillMaxSize()) { UpdateBanner(Modifier.align(androidx.compose.ui.Alignment.BottomEnd)) } },
        "my-words" to { remember { listOf("壬氏" to "月の宮を出るのは初めてだ", "猫猫" to "毒見役の猫猫です").forEach { (w, s) -> wordLog().look(io.github.pedrubik2000.kumapie.lang.LoggedWord(w, s, "", "kitsu:1:1", "Demo", "Ep 1", 71.0, 0L, 0, false)) } }; Box(Modifier.fillMaxSize().padding(48.dp)) { Column(Modifier.widthIn(max = 1200.dp)) { MyWords() } } },
        "personal-entry" to { PersonalEditor("壬氏") {} },
        *Onboarding.STEPS.mapIndexed { i, key -> "setup-$key" to @Composable { SetupScreen(settings, i) } }.toTypedArray(),
        "setup-rd-code" to { SetupScreen(settings, 5, RdAuth.Device("x", "ABCD1234EFGH", "https://real-debrid.com/device", 5, 600)) },
        "setup-folder" to { remember { LocalFiles.setFolder(settings, demo) }; SetupScreen(settings, 5) },
        "setup-pair" to { SetupScreen(settings, 0, stage0 = 1) },
        "setup-main" to { SetupScreen(settings, 0, stage0 = 2, from0 = "Living room tablet") },
        "setup-copied" to { remember { Onboarding.markCopied(settings.prefs, setOf(Onboarding.WATCHING, Onboarding.REVIEW, Onboarding.SHOWS, Onboarding.SOURCES)) }; SetupScreen(settings, 5, from0 = "Living room tablet") },
        "setup-main-copied" to { remember { Onboarding.markCopied(settings.prefs, setOf(Onboarding.WATCHING, Onboarding.REVIEW, Onboarding.SHOWS, Onboarding.SOURCES)) }; SetupScreen(settings, 0, stage0 = 2, from0 = "Living room tablet") },
        "setup-all-set" to { SetupScreen(settings, 7) },
        "settings-addons" to @Composable { SettingsScreen("sources", "addons") },
        *SECTIONS.map { (key, _) -> "settings-$key" to @Composable { SettingsScreen(key) } }.toTypedArray(),
    ).map { (name, page) -> Triple(name, 160) @Composable { Box(Modifier.fillMaxSize().background(Color.Black)) { page() } } }
    for ((name, frames, page) in pages.filter { if (args.size < 2) it.first != "player" else it.first in args.drop(1) }) {
        val scene = ImageComposeScene(2560, 1440, Density(if (name.startsWith("setup")) 1.6f else 1f)) { page() }
        var t = 0L
        repeat(frames) { scene.render(t); t += 100_000_000; Thread.sleep(100) }
        File(out, "desktop-$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
}
