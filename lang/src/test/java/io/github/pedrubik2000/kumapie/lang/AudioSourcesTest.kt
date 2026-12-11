package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.nio.file.Files
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class AudioSourcesTest {
    private val fixture = File(javaClass.classLoader!!.getResource("fastaudio/manifest.json")!!.toURI()).parentFile!!
    private val root = Files.createTempDirectory("audiosources").toFile()
    private var server: HubServer? = null

    @After fun done() { server?.stop(); AudioSources.stop(); root.deleteRecursively() }

    @Test fun orderDefaultsMovesAndSwitchesOff() {
        assertEquals(listOf("pack", "hub", "jpod", "voicevox"), AudioSources.on(null))
        assertEquals(listOf("jpod", "pack", "voicevox"), AudioSources.on("jpod,-hub,junk"))
        assertEquals("jpod,-hub,pack,voicevox", AudioSources.write(AudioSources.read("jpod,-hub")))
        assertEquals("hub,pack,jpod,voicevox", AudioSources.move(null, "hub", -1))
        assertEquals("pack,hub,jpod,voicevox", AudioSources.move(null, "pack", -1))
        assertEquals("pack,hub,-jpod,voicevox", AudioSources.set(null, "jpod", false))
    }

    @Test fun unknownTokensSurviveButNeverShow() {
        assertEquals("jpod,-x,hub,pack,voicevox", AudioSources.write(AudioSources.read("jpod,-x,hub")))
        assertEquals("hub,-x,jpod,pack,voicevox", AudioSources.move("jpod,-x,hub", "hub", -1))
        assertEquals(listOf("jpod", "hub", "pack", "voicevox"), AudioSources.on("jpod,-x,hub"))
        assertEquals(listOf("jpod", "hub", "pack", "voicevox"), AudioSources.rows("jpod,y,hub").map { it.first })
    }

    @Test fun missesAreRememberedAndANewSayCancelsTheOld() = runBlocking {
        val misses = AudioSources.Misses()
        var looked = 0
        repeat(2) { assertNull(misses.find("日本|") { looked++; null }) }
        assertEquals(1, looked)
        assertEquals("x", misses.find("other") { "x" })
        var t = 0L
        val timed = AudioSources.Misses(1000) { t }
        assertNull(timed.find("k") { null })
        assertNull(timed.find("k") { "too soon" })
        t = 1001
        assertEquals("again", timed.find("k") { "again" })
        val played = mutableListOf<Int>()
        val speaker = AudioSources.Speaker(this)
        speaker.say { delay(500); played += 1 }
        speaker.say { played += 2 }.join()
        delay(600)
        assertEquals(listOf(2), played)
    }

    @Test fun aClosedPackAnswers500InsteadOfThrowing() {
        val copy = File(root, "pack").also { fixture.copyRecursively(it) }
        AudioSources.pack(copy)!!.close()
        assertEquals(500, AudioSources.yomitan(copy, "/v/481492d40618feaa/audio/0").first)
        assertEquals(500, AudioSources.hub(copy, mapOf("term" to "日本")).first)
        File(copy, FastAudio.MANIFEST).setLastModified(System.currentTimeMillis() + 5_000)
        assertEquals(200, AudioSources.hub(copy, mapOf("term" to "日本")).first)
    }

    @Test fun headAnswersHeadersOnlyAndLongLinesAreRefused() {
        val port = AudioSources.serve(fixture, 0)!!
        val q = "/?term=" + URLEncoder.encode("日本", "UTF-8")
        val c = (URL("http://127.0.0.1:$port$q").openConnection() as HttpURLConnection).apply { requestMethod = "HEAD" }
        assertEquals(200, c.responseCode)
        assertEquals(true, c.contentLengthLong > 0)
        assertEquals(0, c.inputStream.use { it.readBytes().size })
        java.net.Socket("127.0.0.1", port).use { s ->
            s.getOutputStream().write(("GET /" + "a".repeat(9000) + " HTTP/1.1\r\n\r\n").toByteArray())
            assertEquals(true, s.getInputStream().bufferedReader().readLine().startsWith("HTTP/1.1 431"))
        }
    }

    @Test fun gatherStopsAtTheFirstHitUnlessAll() {
        val asked = mutableListOf<String>()
        fun src(id: String, n: Int): () -> List<AudioSources.Candidate> = { asked += id; List(n) { AudioSources.Candidate("$id$it", "mp3") { null } } }
        val sources = mapOf("pack" to src("pack", 0), "hub" to src("hub", 2), "jpod" to src("jpod", 1), "voicevox" to { error("boom") })
        assertEquals(listOf("hub0"), AudioSources.gather(listOf("pack", "hub", "jpod"), sources, all = false).map { it.name })
        assertEquals(listOf("pack", "hub"), asked)
        assertEquals(listOf("jpod0", "hub0", "hub1"), AudioSources.gather(listOf("jpod", "voicevox", "hub"), sources, all = true).map { it.name })
    }

    @Test fun yomitanListAndClipsOverLoopback() {
        val port = AudioSources.serve(fixture, 0)!!
        fun get(path: String) = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection)
        val q = "/?term=" + URLEncoder.encode("日本", "UTF-8") + "&reading=" + URLEncoder.encode("にほん", "UTF-8")
        val o = JSONObject(get(q).inputStream.use { String(it.readBytes()) })
        assertEquals("audioSourceList", o.getString("type"))
        val list = o.getJSONArray("audioSources").let { a -> List(a.length()) { a.getJSONObject(it) } }
        assertEquals(listOf("NHK 2016", "JapanesePod101", "Forvo", "Forvo"), list.map { it.getString("name") })
        assertEquals(setOf("name", "url"), list[0].keys().asSequence().toSet())
        val url = list[0].getString("url")
        assertEquals(true, url.startsWith("http://127.0.0.1:5050/v/481492d40618feaa/audio/"))
        val c = get(url.removePrefix("http://127.0.0.1:5050"))
        assertEquals("audio/ogg", c.contentType)
        assertEquals("NHK-1", c.inputStream.use { String(it.readBytes()) })
        assertEquals("audio/mpeg", get(list[1].getString("url").removePrefix("http://127.0.0.1:5050")).contentType)
        assertEquals(404, get("/v/0000000000000000/audio/0").responseCode)
        assertEquals(0, AudioSources.yomitan(fixture, q, on = false).third.let { JSONObject(String(it)).getJSONArray("audioSources").length() })
    }

    @Test fun hubRouteServesTheBestClipAndTheList() {
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tv", "sec")
        ShareRoutes.add(h, SavedEpisodes(File(root, "saved")), File(root, "none"), File(root, "cache"), audio = fixture) { emptyList() }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        val best = AudioSources.hubBest(address, "Tv", "sec", "日本", "にほん").single()
        assertEquals("NHK-1", String(best.bytes()!!))
        val all = AudioSources.hubCandidates(address, "Tv", "sec", "日本", "にほん")
        assertEquals(listOf("NHK 2016", "JapanesePod101", "Forvo", "Forvo"), all.map { it.name })
        assertEquals(listOf("opus", "mp3"), all.take(2).map { it.ext })
        assertEquals(listOf("NHK-1", "JPOD", "FZ", "FORVO"), all.map { String(it.bytes()!!) })
        assertEquals(emptyList<String>(), AudioSources.hubBest(address, "Tv", "sec", "日", "").map { it.name })
        assertEquals(emptyList<String>(), AudioSources.hubBest(address, "Tv", "wrong", "日本", "").map { it.name })
        val stale = PeerSync.open(address, AudioSources.ROUTE + "?id=0&v=old", "Tv", "sec")
        assertEquals(409, stale.responseCode)
        assertNull(AudioSources.hubBest("127.0.0.1:1", "Tv", "sec", "日本", "").firstOrNull())
    }
}
