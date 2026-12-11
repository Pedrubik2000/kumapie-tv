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
        val strings = mapOf("日本" to 3177284604324879296L, "にほん" to -7633045694098017185L, "食べる" to -3540790794035353638L,
            "走れメロス".repeat(3) to 7188605837058531123L, "お".repeat(100) to -4237129864990311389L)
        strings.forEach { (s, h) -> assertEquals(s, h, FastAudio.hash(s.toByteArray())) }
        val lengths = mapOf(0 to 3244421341483603138L, 1 to 1433843135270481901L, 2 to 2058273368586827884L, 3 to -6266602912829716452L,
            4 to 7895465118229274323L, 5 to -7384178388048917705L, 8 to 6941064856527638883L, 9 to -72226354546400344L,
            16 to -5131753158909839995L, 17 to 8163341949877205007L, 32 to 1873302701886544469L, 33 to 4486878507168070088L,
            64 to 2917965298538373825L, 65 to -9038134159117547962L, 96 to -1115511928276236477L, 97 to 2137665177113230204L,
            128 to 7440608504995537343L, 129 to -4150982730466284604L, 200 to 8389308914288017243L, 240 to 7229805477010515663L,
            241 to -8364630114420064745L, 1000 to 7804479483783519874L, 1024 to -7241394453710343503L, 1025 to -9192937061388044938L,
            2048 to -6060151295482384687L, 3000 to -3994278647677818051L)
        lengths.forEach { (n, h) -> assertEquals("length $n", h, FastAudio.hash(ByteArray(n) { ((it * 7 + 3) % 256).toByte() })) }
    }

    @Test fun lookupKeepsSourceOrderAndFiltersByReading() {
        FastAudio(fixture).use { f ->
            assertEquals(listOf("nhk16", "nhk16", "jpod", "forvo", "forvo"), f.lookup("日本").map { it.source })
            val got = f.lookup("日本", "にほん")
            assertEquals(listOf("nhk16" to "にほん", "jpod" to "にほん", "forvo" to "にほん", "forvo" to null), got.map { it.source to it.reading })
            assertEquals(listOf("NHK-1", "JPOD", "FZ", "FORVO"), got.map { String(f.bytes(it)) })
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
        fun take(mine: File) = FastAudio.take(mine, address, "Tab", "sec", listed.getLong("size")) { _, _ -> }
        val first = File(root, "first/ja-audio-fast")
        File(root, "first/ja-audio-fast.take/$version").apply { mkdirs(); File(this, "audio.pack").writeBytes("fz".toByteArray()) }
        take(first)
        assertTrue(!File(root, "first/ja-audio-fast.take").exists())
        val again = File(root, "again/ja-audio-fast").apply { File(this, "versions/old").mkdirs() }
        take(again)
        assertEquals(listOf(version), File(again, "versions").list()!!.toList())
        val stage = File(root, "again/ja-audio-fast.take/$version").apply { mkdirs(); File(this, "audio.pack").writeBytes(ByteArray(100)) }
        assertTrue(runCatching { take(again) }.exceptionOrNull()?.message.orEmpty().contains("wrong size"))
        assertTrue(!stage.exists())
        FastAudio(first).use { assertEquals(listOf("NHK-1", "JPOD", "fz", "FORVO"), it.lookup("日本", "にほん").map { c -> String(it.bytes(c)) }) }
        FastAudio(again).use { assertEquals("FZ", String(it.bytes(it.lookup("日本", "にほん")[2]))) }
    }
}
