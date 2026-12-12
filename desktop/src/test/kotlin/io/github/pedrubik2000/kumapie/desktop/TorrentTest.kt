package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.torrent.TorrentEngine
import io.github.pedrubik2000.kumapie.torrent.TorrentRef
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TorrentTest {
    @Test
    fun sidecarStreamsFirstMegabyte() {
        if (System.getenv("KUMAPIE_TEST_APPDATA").isNullOrBlank() || System.getenv("KUMAPIE_TORRENT_TEST").isNullOrBlank()) return
        val ref = TorrentRef("08ada5a7a6183aae1e09d831df6748d566095a10", -1, "Sintel", listOf("http://tracker.opentrackr.org:1337/announce", "http://tracker.torrent.eu.org:451/announce"))
        val cache = File(System.getenv("APPDATA"), "kumapie/cache").apply { mkdirs() }
        val owner = Any()
        val steps = mutableListOf<String>()
        val stream = try {
            runBlocking { TorrentEngine.open(owner, ref, cache) { steps += it } }
        } catch (e: io.github.pedrubik2000.kumapie.torrent.TorrentException) {
            println("skipped: no data in loopback-only mode with http trackers (${e.message})")
            TorrentEngine.release(owner)
            return
        }
        try {
            println("steps: ${steps.distinct()}")
            val c = URL(stream.url).openConnection()
            c.setRequestProperty("Range", "bytes=0-1048575")
            val bytes = c.getInputStream().use { it.readNBytes(1 shl 20) }
            assertEquals(1 shl 20, bytes.size)
            assertTrue(bytes.any { it.toInt() != 0 })
        } finally {
            TorrentEngine.release(owner)
        }
        val gone = (0..100).any { Thread.sleep(100); ProcessHandle.allProcesses().noneMatch { p -> p.info().command().orElse("").endsWith("torrsrv.exe") } }
        assertTrue(gone)
    }
}

class SlotTest {
    @Test
    fun onlyTheOwnerStopsAndLateSpawnsStopThemselves() {
        val stopped = mutableListOf<String>()
        val slot = io.github.pedrubik2000.kumapie.torrent.Slot<String> { stopped += it }
        val a = Any()
        val b = Any()
        val ga = slot.claim(a)
        val gb = slot.claim(b)
        assertTrue(!slot.offer(ga, "A"))
        assertEquals(listOf("A"), stopped)
        assertTrue(slot.offer(gb, "B"))
        slot.release(a)
        assertEquals(listOf("A"), stopped)
        val gc = slot.claim(b)
        assertEquals(listOf("A", "B"), stopped)
        assertTrue(slot.offer(gc, "C"))
        slot.drop("X")
        assertEquals(listOf("A", "B", "X"), stopped)
        assertTrue(slot.busy())
        slot.release(b)
        assertEquals(listOf("A", "B", "X", "C"), stopped)
        assertTrue(!slot.busy())
    }
}
