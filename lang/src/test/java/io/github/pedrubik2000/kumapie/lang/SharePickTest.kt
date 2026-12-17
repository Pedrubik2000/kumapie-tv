package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.SharePick.From
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.nio.file.Files

class SharePickTest {
    @Test fun thisDeviceWinsThenThePeerThenDebrid() {
        assertEquals(From.HERE, SharePick.from("a", setOf("a"), setOf("a")))
        assertEquals(From.PEER, SharePick.from("b", setOf("a"), setOf("b")))
        assertEquals(From.ELSEWHERE, SharePick.from("c", setOf("a"), setOf("b")))
    }

    @Test fun seriesRunsFromTheNextEpisodeToTheEndSkippingSavedOnes() {
        val ids = listOf("s:1:1", "s:1:2", "s:1:3", "s:1:4")
        assertEquals(listOf("s:1:2", "s:1:4"), SharePick.series(ids, "s:1:2", setOf("s:1:3")))
        assertEquals(ids, SharePick.series(ids, "s:1:1", emptySet()))
        assertTrue(SharePick.series(ids, null, emptySet()).isEmpty())
        assertTrue(SharePick.series(ids, "gone", emptySet()).isEmpty())
    }

    @Test fun aTakenDictionaryLandsAfterTheOnesTheOtherDeviceHasBeforeIt() {
        fun d(t: String, lang: String = "ja") = YomitanDictionaries.Dict("f$t", t, lang, "", 1, 0, 0, 0)
        fun s(t: String) = ShareClient.Dict("f$t", t, 0)
        val mine = listOf(d("A"), d("E", "en"), d("C"))
        val theirs = listOf(s("A"), s("B"), s("C"))
        assertEquals(1, DictTake.placeLikeThem(mine, d("B"), s("B"), theirs))
        assertEquals(0, DictTake.placeLikeThem(mine, d("Z"), s("Z"), listOf(s("Z"), s("A"))))
        assertEquals(3, DictTake.placeLikeThem(mine, d("X", "de"), s("X"), theirs))
    }

    @Test fun anOlderRevisionOfADictionaryIHaveIsNotOffered() {
        val url = "https://example.org/jmdict/index.json"
        val mine = listOf(YomitanDictionaries.Dict("JMdict.2026-12-17", "JMdict [2026-12-17]", "ja", "", 1, 0, 0, 0, indexUrl = url))
        fun s(folder: String, title: String, index: String?) = ShareClient.Dict(folder, title, 1, org.json.JSONObject().put("indexUrl", index ?: ""))
        val theirs = listOf(s("JMdict.2026-12-12", "JMdict [2026-12-12]", url), s("KANJIDIC", "KANJIDIC", null))
        assertEquals(listOf("KANJIDIC"), DictTake.missing(mine, theirs).map { it.folder })
    }

    @Test fun deleteWatchedSkipsTheOpenEpisode() {
        val root = Files.createTempDirectory("open").toFile()
        val store = SavedEpisodes(root)
        val now = 10 * DeleteWatched.AFTER_MS
        val ids = listOf("s:1:1", "s:1:2")
        ids.forEach { id -> store.part(id, "mkv").writeText("x"); store.finish(SavedEpisodes.Meta(id, "s", "S", 1, 0, 1L, "mkv"), store.part(id, "mkv")) }
        val marks = io.github.pedrubik2000.kumapie.data.SeenMarks.write(ids.associateWith { io.github.pedrubik2000.kumapie.data.SeenMarks.Mark(true, 2L) })
        assertEquals(listOf("s:1:2"), DeleteWatched.run(store, marks, now, setOf("s:1:1")))
        root.deleteRecursively()
    }

    @Test fun sweepDeletesWatchedOnlyWhenTheSwitchIsOnAndNeverTheOpenOne() {
        val root = Files.createTempDirectory("sweep").toFile()
        val store = SavedEpisodes(root)
        val ids = listOf("s:1:1", "s:1:2")
        ids.forEach { id -> store.part(id, "mkv").writeText("x"); store.finish(SavedEpisodes.Meta(id, "s", "S", 1, 0, 1L, "mkv"), store.part(id, "mkv")) }
        val marks = io.github.pedrubik2000.kumapie.data.SeenMarks.write(ids.associateWith { io.github.pedrubik2000.kumapie.data.SeenMarks.Mark(true, 2L) })
        val prefs = SetupBundleTest.Prefs(mapOf(io.github.pedrubik2000.kumapie.data.SeenMarks.KEY to marks, DeleteWatched.KEY to false))
        assertEquals(null, store.sweep(prefs, "s:1:1"))
        prefs.map[DeleteWatched.KEY] = true
        kotlinx.coroutines.runBlocking { store.sweep(prefs, "s:1:1")!!.join() }
        assertEquals(listOf("s:1:1"), store.list().map { it.id })
        root.deleteRecursively()
    }

    @Test fun fixedSignedHeadersServeEveryRange() {
        val root = Files.createTempDirectory("pick").toFile()
        val bytes = ByteArray(100_000) { (it % 251).toByte() }
        val store = SavedEpisodes(File(root, "pc"))
        val meta = SavedEpisodes.Meta("kitsu:7:3", "kitsu:7", "Show", 3, 0, 1L, "mkv")
        store.part(meta.id, meta.ext).writeBytes(bytes)
        store.finish(meta, store.part(meta.id, meta.ext))
        val hub = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        hub.store.addPeer("Tab", "sec")
        ShareRoutes.add(hub, store, File(root, "none"), File(root, "cache")) { emptyList() }
        hub.start()
        try {
            val address = "127.0.0.1:${hub.localPort}"
            val url = SharePick.fileUrl(address, meta.id)
            val headers = SharePick.signed(address, url, "Tab", "sec")
            assertTrue(SharePick.signed(address, "http://other:1/share/file?id=x", "Tab", "sec").isEmpty())
            for (from in listOf(0, 5000, 99_000)) {
                val c = URL(url).openConnection() as HttpURLConnection
                headers.forEach(c::setRequestProperty)
                c.setRequestProperty("Range", "bytes=$from-")
                assertTrue(c.responseCode in 200..206)
                assertArrayEquals(bytes.copyOfRange(from, bytes.size), c.inputStream.use { it.readBytes() })
            }
        } finally { hub.stop(); root.deleteRecursively() }
    }
}
