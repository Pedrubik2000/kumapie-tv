package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.nio.file.Files

class HubAnkiTest {
    private val root = Files.createTempDirectory("hubanki").toFile()
    private var server: HubServer? = null

    @After fun done() { server?.stop(); root.deleteRecursively() }

    @Test fun cardAndItsMediaReachTheHubAnkiAndFailuresSayWhy() {
        val seen = mutableListOf<Triple<Map<String, String>, String, String?>>()
        var next: Throwable? = null
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tv", "sec")
        HubAnki.add(h) { f, t, dir -> next?.let { throw it }; seen += Triple(f, t, File(dir, "a.ogg").takeIf { it.isFile }?.readText()) }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        val media = File(root, "media").apply { mkdirs() }
        File(media, "a.ogg").writeText("SOUND")
        val fields = mapOf("Word" to "猫", "Sentence Audio" to "[audio:a.ogg]")
        assertEquals(true, HubAnki.send(address, "Tv", "sec", fields, "kumapie x", media).getOrThrow())
        assertEquals(Triple(fields, "kumapie x", "SOUND"), seen.single())
        next = IllegalStateException("cannot create note because it is a duplicate")
        assertEquals(false, HubAnki.send(address, "Tv", "sec", fields, "", media).getOrThrow())
        next = IllegalStateException("Anki is off on the PC")
        assertEquals("Anki is off on the PC", HubAnki.send(address, "Tv", "sec", fields, "", media).exceptionOrNull()?.message)
        assertTrue(HubAnki.send(address, "Tv", "wrong", fields, "", media).isFailure)
        assertTrue(HubAnki.send("127.0.0.1:1", "Tv", "sec", fields, "", media).isFailure)
    }

    @Test fun copyAllCountsSentSkippedAndFailed() {
        val cards = listOf(mapOf("Word" to "a") to "", mapOf("Word" to "b") to "", mapOf("Word" to "c") to "")
        val r = HubAnki.copyAll(cards) { f, _ -> when (f["Word"]) { "a" -> Result.success(true); "b" -> Result.success(false); else -> Result.failure(IllegalStateException("no")) } }
        assertEquals(listOf(1, 1, 1, "no"), listOf(r.sent, r.skipped, r.failed, r.first))
    }
}
