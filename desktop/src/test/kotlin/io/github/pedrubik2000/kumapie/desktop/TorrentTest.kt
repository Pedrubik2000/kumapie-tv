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
        val ref = TorrentRef.of(org.json.JSONObject().put("infoHash", "08ada5a7a6183aae1e09d831df6748d566095a10"))!!
        val cache = File(System.getenv("APPDATA"), "kumapie/cache").apply { mkdirs() }
        val steps = mutableListOf<String>()
        val stream = runBlocking { TorrentEngine.open(ref, cache) { steps += it } }
        try {
            println("steps: ${steps.distinct()}")
            val c = URL(stream.url).openConnection()
            c.setRequestProperty("Range", "bytes=0-1048575")
            val bytes = c.getInputStream().use { it.readNBytes(1 shl 20) }
            assertEquals(1 shl 20, bytes.size)
            assertTrue(bytes.any { it.toInt() != 0 })
        } finally {
            TorrentEngine.release()
        }
        val gone = (0..100).any { Thread.sleep(100); ProcessHandle.allProcesses().noneMatch { p -> p.info().command().orElse("").endsWith("torrsrv.exe") } }
        assertTrue(gone)
    }
}
