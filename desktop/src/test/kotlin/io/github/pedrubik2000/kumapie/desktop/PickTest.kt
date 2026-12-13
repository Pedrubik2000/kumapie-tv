package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.torrent.Stall
import io.github.pedrubik2000.kumapie.torrent.warm
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PickTest {
    private fun t(name: String, seeders: Int) = JSONObject().put("file", name).put("torrent", true).put("seeders", seeders)

    @Test
    fun skipsTheEmptySwarmForTheSeededOne() {
        val list = listOf(t("Salieri", 2), t("Judas", 85), t("Other", 40))
        assertEquals("Judas", seededPick(list)?.getString("file"))
    }

    @Test
    fun takesTheBiggestSwarmNotTheFirstSeededOne() {
        assertEquals("Rebirth", seededPick(listOf(t("AnimeIn4K", 19), t("Rebirth", 258), t("Batch", 155)))?.getString("file"))
        assertEquals("B", seededPick(listOf(t("A", 2), t("B", 7), t("C", 3)))?.getString("file"))
        assertNull(seededPick(emptyList()))
    }

    @Test
    fun directLinksKeepPriority() {
        val direct = JSONObject().put("file", "RD").put("url", "https://x")
        assertEquals("RD", seededPick(listOf(t("Judas", 85), direct))?.getString("file"))
    }

    @Test
    fun stallCountsOnlySilence() {
        val s = Stall(60_000, 0)
        assertEquals(false, s.stuck(30_000, 0, 0))
        assertEquals(false, s.stuck(80_000, 0, 5_000))
        assertEquals(false, s.stuck(120_000, 4_000, 0))
        assertEquals(false, s.stuck(170_000, 4_000, 0))
        assertEquals(true, s.stuck(181_000, 4_000, 0))
    }

    @Test
    fun tricklingRateStillEndsWithoutGrowth() {
        val s = Stall(60_000, 0)
        assertEquals(false, s.stuck(0, 1, 0))
        for (t in 30_000L..180_000L step 30_000) assertEquals(false, s.stuck(t, 1, 100))
        assertEquals(true, s.stuck(181_000, 1, 100))
    }

    @Test
    fun warmCountsWhatArrivedAndStopsAtNeed() {
        val read = AtomicLong()
        warm(ByteArrayInputStream(ByteArray(300_000)), 200_000, read)
        assertEquals(200_000, read.get())
        val short = AtomicLong()
        warm(ByteArrayInputStream(ByteArray(1_000)), 200_000, short)
        assertEquals(1_000, short.get())
    }

    @Test
    fun savedEpisodesMoveToTheNewFolderAndNothingIsOverwritten() {
        val old = kotlin.io.path.createTempDirectory("saved-old").toFile()
        val target = kotlin.io.path.createTempDirectory("saved-new").toFile()
        fun episode(dir: java.io.File, video: String) = dir.apply { mkdirs() }.also { it.resolve("video.mkv").writeText(video); it.resolve("meta.json").writeText("{}") }
        episode(java.io.File(old, "ep1"), "a")
        episode(java.io.File(old, "ep2"), "old")
        episode(java.io.File(target, "ep2"), "new")
        java.io.File(old, "copying").apply { mkdirs() }.resolve("video.mkv.part").writeText("p")
        moveSaved(old, target)
        assertEquals("a", target.resolve("ep1/video.mkv").readText())
        assertEquals("new", target.resolve("ep2/video.mkv").readText())
        assertEquals("old", old.resolve("ep2/video.mkv").readText())
        assertEquals("p", old.resolve("copying/video.mkv.part").readText())
        moveSaved(old.resolve("ep2"), old.resolve("ep2/inner"))
        assertEquals("old", old.resolve("ep2/video.mkv").readText())
        moveSaved(target, target)
        assertEquals("a", target.resolve("ep1/video.mkv").readText())
    }

    @Test
    fun logLinesAreScrubbedAndCapped() {
        val f = kotlin.io.path.createTempDirectory("log").toFile().resolve("log.txt")
        val out = java.io.PrintStream(LogOut(f, cap = 200, home = "C:\\Users\\Mara"), true, Charsets.UTF_8)
        out.println("stream http://127.0.0.1:5000/stream?idx=4&t=abc123secret failed")
        out.println("open C:\\Users\\Mara\\Videos\\ep01.mkv and C:/Users/Mara/x.mkv")
        val text = f.readText()
        assertTrue("abc123secret" !in text)
        assertTrue("Mara" !in text)
        assertTrue("%USERPROFILE%\\Videos\\ep01.mkv" in text)
        repeat(20) { out.println("x".repeat(50)) }
        out.println("last line")
        val old = f.resolveSibling("log.old.txt")
        assertTrue(f.length() < 300)
        assertTrue(old.exists() && old.length() < 300)
        assertTrue("last line" in f.readText())
    }
}
