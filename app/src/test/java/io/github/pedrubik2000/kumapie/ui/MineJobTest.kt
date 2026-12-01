package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Line
import io.github.pedrubik2000.kumapie.data.Pic
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.lang.Miner
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A mine job written at the press and read back after a restart gives the miner the same inputs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MineJobTest {
    private val scene = Scene(
        id = "s3:1", index = 41, start = 61.2, end = 64.05, target = true, level = 2, seen = false,
        cues = listOf(Cue(61.2, 63.8, listOf(Segment("それは", null), Segment("届か", "届く"), Segment("ない", null)))),
        english = listOf(Line(61.0, 64.0, "It won't reach.")), meanings = mapOf("届く" to "reach"),
        base = null, pics = listOf(Pic(60.0, 0.5, "file:///x.webp", null)),
    )
    private val episode = EpisodeDetail(id = "alone:7", show = "Frieren", title = "Ep 3", lang = "ja", duration = 1440.0,
        video = "http://127.0.0.1:1/v.mkv", resume = 3.0, scenes = listOf(scene), words = emptyMap())

    @Test fun roundTrip() {
        val job = MineJob("1733", episode, scene, 0, 3, "届か", "届く", "届く", "とどく", "/f/1733.wav")
        val back = MineJob.of(job.json())
        assertEquals(job.copy(episode = back.episode, scene = back.scene), back)
        assertEquals(listOf(episode.id, episode.show, episode.title, episode.lang, episode.video),
            back.episode.let { listOf(it.id, it.show, it.title, it.lang, it.video) })
        assertEquals(scene.copy(level = null, meanings = emptyMap()), back.scene)
        assertEquals(scene.cues[0].text, back.scene.cues[0].text)
        assertEquals(Miner.lineMs(scene.cues), Miner.lineMs(back.scene.cues))
        assertEquals(scene.picAt(62.0), back.scene.picAt(62.0))
    }

    @Test fun writeIsWholeOrNothing() {
        val dir = java.nio.file.Files.createTempDirectory("jobs").toFile()
        val f = java.io.File(dir, "9.json")
        MineQueue.write(f, "{}")
        assertEquals("{}", f.readText())
        assertEquals(listOf("9.json"), dir.list()?.toList())
        dir.deleteRecursively()
    }

    @Test fun nullsStayNull() {
        val job = MineJob("1", episode, scene.copy(pics = emptyList(), base = "file:///b.webp"), 0, 0, "それは", "それ", "それ", "")
        val back = MineJob.of(job.json())
        assertEquals(job.copy(episode = back.episode, scene = job.scene.copy(level = null, meanings = emptyMap())), back)
    }
}
