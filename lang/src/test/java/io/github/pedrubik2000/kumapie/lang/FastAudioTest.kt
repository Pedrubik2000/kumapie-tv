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

class FastAudioTest {
    private val fixture = File(javaClass.classLoader!!.getResource("fastaudio/manifest.json")!!.toURI()).parentFile!!
    private val root = Files.createTempDirectory("fastaudio").toFile()
    private var server: HubServer? = null

    @After fun done() { server?.stop(); root.deleteRecursively() }

    @Test fun xxh3MatchesPython() {
        val want = mapOf("日本" to 3177284604324879296L, "にほん" to -7633045694098017185L, "食べる" to -3540790794035353638L, "" to 3244421341483603138L,
            "a" to -1817709641818812897L, "abcdefghijklmnop" to 4412624702490859688L, "走れメロス".repeat(3) to 7188605837058531123L, "お".repeat(100) to -4237129864990311389L)
        want.forEach { (s, h) -> assertEquals(s, h, FastAudio.hash(s.toByteArray())) }
    }

    @Test fun lookupKeepsSourceOrderAndFiltersByReading() {
        FastAudio(fixture).use { f ->
            assertEquals(listOf("nhk16", "nhk16", "jpod", "forvo"), f.lookup("日本").map { it.source })
            val got = f.lookup("日本", "にほん")
            assertEquals(listOf("nhk16" to "にほん", "jpod" to "にほん", "forvo" to null), got.map { it.source to it.reading })
            assertEquals(listOf("NHK-1", "JPOD", "FORVO"), got.map { String(f.bytes(it)) })
            assertEquals(listOf(4, 1), listOf(got[0].mime, got[1].mime))
            assertEquals("NHK 2016", got[0].name)
            assertEquals("j/にほん.mp3", got[1].path)
            assertTrue(f.lookup("日").isEmpty())
            assertEquals("a/1.opus", f.lookup("にほん").single().path)
        }
    }

    @Test fun takeFromTheHubResumesAndReplacesTheOldVersion() {
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tab", "sec")
        ShareRoutes.add(h, SavedEpisodes(File(root, "saved")), File(root, "none"), File(root, "cache"), audio = fixture) { emptyList() }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        val listed = ShareClient.list(address, "Tab", "sec").audio!!
        val version = listed.getString("version")
        val mine = File(root, "tab/ja-audio-fast").apply { File(this, "versions/old").mkdirs() }
        File(root, "tab/ja-audio-fast.take/$version").apply { mkdirs(); File(this, "audio.pack").writeBytes("XXXXX".toByteArray()) }
        FastAudio.take(mine, address, "Tab", "sec", listed.getLong("size")) { _, _ -> }
        assertEquals(listOf(version), File(mine, "versions").list()!!.toList())
        assertTrue(!File(root, "tab/ja-audio-fast.take").exists())
        FastAudio(mine).use { assertEquals(listOf("NHK-1", "JPOD", "XXXXX"), it.lookup("日本", "にほん").map { c -> String(it.bytes(c)) }) }
    }
}
