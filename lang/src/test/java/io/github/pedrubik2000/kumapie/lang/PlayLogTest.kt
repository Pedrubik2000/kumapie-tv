package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.URLDecoder
import java.nio.file.Files

class PlayLogTest {
    private val root = Files.createTempDirectory("plays").toFile()
    private var server: HubServer? = null

    @After fun done() { server?.stop(); Plays.dir = null; root.deleteRecursively() }

    private fun play(n: Int = 1, errors: List<String> = emptyList()) = Play(1_000L + n, "Ore Monogatari!!", 24, "torrent", "Torrentio 1080p",
        "Jimaku Ore.Monogatari.E24.srt", "none", "offset 52.00 s from lines heard, 30 in 4.2 s", "ja", 1420.5, 1401.0, errors)

    @Test fun streamKinds() {
        assertEquals("torrent", Plays.mode("torrent://abc?name=x.mkv"))
        assertEquals("Real-Debrid", Plays.mode("https://abc.download.real-debrid.com/d/XYZ/x.mkv"))
        assertEquals("stream", Plays.mode("https://host.example/x.mkv"))
        assertEquals("from another device", Plays.mode("http://192.168.0.65:8770/share/file?id=1"))
        assertEquals("downloaded", Plays.mode("file:///storage/emulated/0/Android/data/x/files/Downloads/a.mkv"))
        assertEquals("local file", Plays.mode("file:///C:/Videos/a.mkv"))
    }

    @Test fun fitSaysHowOrThatItCouldNot() {
        assertEquals("offset 52.00 s from lines heard, 30 in 4.2 s", Plays.fit("jimaku", 52.0, false, 52.0, "lines heard, 30", 4200, 0.0))
        assertEquals("couldn't align, offset 0.00 s kept, nudged +1.50 s by hand", Plays.fit("jimaku", null, false, 0.0, "", null, 1.5))
        assertTrue(Plays.fit("jimaku", 1.0, true, 1.0, "x", null, 0.0).endsWith("some parts couldn't align"))
        assertEquals("embedded subtitles, nothing to fit", Plays.fit("file", null, false, 0.0, "", null, 0.0))
    }

    @Test fun theLogKeepsTheLast200AndReadsBack() {
        Plays.dir = root
        repeat(Plays.MAX + 5) { Plays.add(play(it)) }
        val all = Plays.all()
        assertEquals(Plays.MAX, all.length())
        assertEquals(1_005L, all.getJSONObject(0).getLong("at"))
        assertEquals(play(Plays.MAX + 4), Play.of(all.getJSONObject(all.length() - 1)))
    }

    @Test fun theIssueCarriesTheNewFieldsAndStillFitsTheQr() {
        val env = CrashEnv("Pixel-abc", "Google Pixel 8a", "35 (15)", "arm64-v8a", "mobile", "1.2.3")
        val r = SubReport("Ore", "kitsu:1", null, 24, "jimaku", "a.srt", 0.0, 0.0, "k", 1.0, null, emptyList(), "", play(errors = listOf("x".repeat(150))))
        val body = URLDecoder.decode(SubReports.issueUrl(r, env).substringAfter("body="), "UTF-8")
        assertTrue(body, body.contains("- Stream: torrent (Torrentio 1080p)"))
        assertTrue(body, body.contains("- Fit: offset 52.00 s"))
        assertTrue(body, body.contains("- Length: video 1420.5 s, last line ends 1401.0 s"))
        for (cap in listOf(CrashReports.QR_CAP, 600)) assertTrue(SubReports.issueUrl(r, env, cap).length <= cap)
        val o = SubReports.json(r, env, org.json.JSONArray().put(play().json()))
        assertEquals("torrent", o.getJSONObject("play").getString("mode"))
        assertEquals(1, o.getJSONArray("plays").length())
    }

    @Test fun reportsReachTheHubFolderAndWaitInTheOutboxWhenItIsOff() {
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tv 1", "sec")
        val folder = File(root, "reports")
        HubReports.add(h) { folder }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        val report = JSONObject().put("kind", "timing").put("at", 5L).put("title", "Ore")
        assertTrue(HubReports.send(address, "Tv 1", "sec", report).isSuccess)
        assertTrue(HubReports.send(address, "Tv 1", "sec", HubReports.plays("Tv 1", org.json.JSONArray().put(play().json()))).isSuccess)
        assertTrue(HubReports.send(address, "Tv 1", "wrong", report).isFailure)
        val mine = File(folder, "Tv_1")
        assertEquals(1, mine.listFiles { f -> f.name.startsWith("report-") }!!.size)
        assertEquals(1, JSONObject(File(mine, "plays.json").readText()).getJSONArray("plays").length())

        val out = HubReports.Outbox(File(root, "out"))
        out.put(report)
        out.put(report.put("at", 6L))
        assertEquals(0, out.flush { HubReports.send("127.0.0.1:1", "Tv 1", "sec", it) })
        assertEquals(2, out.waiting().size)
        assertEquals(2, out.flush { HubReports.send(address, "Tv 1", "sec", it) })
        assertFalse(out.waiting().isNotEmpty())
    }
}
