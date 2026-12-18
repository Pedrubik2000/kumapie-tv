package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.SeenMarks
import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.util.zip.ZipFile

class ShareTest {
    private val root = Files.createTempDirectory("share").toFile()
    private val bytes = ByteArray(300_000) { (it % 251).toByte() }
    private val meta = SavedEpisodes.Meta("tt123:1:5", "tt123", "Show", 5, 0, 1L, "mkv")
    private var server: HubServer? = null

    @After fun done() { server?.stop(); root.deleteRecursively() }

    private fun saved(dir: String) = SavedEpisodes(File(root, dir)).also { s ->
        s.part(meta.id, meta.ext).writeBytes(bytes)
        s.finish(meta.copy(size = bytes.size.toLong()), s.part(meta.id, meta.ext))
    }

    private fun hub(store: SavedEpisodes, dicts: File): String {
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tab", "sec")
        ShareRoutes.add(h, store, dicts, File(root, "cache")) { listOf("jmdict" to "JMdict") }
        h.start()
        server = h
        return "127.0.0.1:${h.localPort}"
    }

    @Test fun aHalfFileNeverListsAndRemoveDeletesTheFolder() {
        val s = SavedEpisodes(File(root, "a"))
        s.part(meta.id, meta.ext).writeBytes(bytes)
        assertTrue(s.list().isEmpty())
        assertNull(s.get(meta.id))
        s.finish(meta, s.part(meta.id, meta.ext))
        assertEquals(listOf(meta), s.list())
        assertFalse(s.folder(meta.id).name.contains(':'))
        assertTrue(s.remove(meta.id))
        assertTrue(s.list().isEmpty())
        assertFalse(s.folder(meta.id).exists())
    }

    @Test fun aCopyFromThePeerResumesWhereThePartStopped() {
        val dicts = File(root, "yomitan").apply { File(this, "jmdict").mkdirs(); File(this, "jmdict/index.json").writeText("{}") }
        val address = hub(saved("pc"), dicts)
        val listing = ShareClient.list(address, "Tab", "sec")
        assertEquals(listOf(meta.id), listing.episodes.map { it.id })
        assertEquals("jmdict", listing.dicts.single().folder)
        val mine = SavedEpisodes(File(root, "tab"))
        mine.part(meta.id, meta.ext).writeBytes(bytes.copyOf(1000))
        var first = -1L
        val got = ShareClient.download(mine, meta, ShareClient.fromPeer(address, "Tab", "sec", meta.id), minFree = 0) { have, total ->
            if (first < 0) first = have
            assertEquals(bytes.size.toLong(), total)
        }
        assertTrue(first > 1000)
        assertEquals(bytes.size.toLong(), got?.size)
        assertArrayEquals(bytes, mine.file(meta.id)!!.readBytes())
    }

    @Test fun aLocalFileIsListedAndServedAndTheSweepNeverSeesIt() {
        val video = File(root, "mine/Dandadan - 05.mkv").apply { parentFile.mkdirs(); writeBytes(bytes) }
        val local = SavedEpisodes.Meta("kitsu:9:5", "kitsu:9", "Dandadan", 5, bytes.size.toLong(), 1L, "mkv")
        val store = saved("pc")
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tab", "sec")
        ShareRoutes.add(h, store, File(root, "none"), File(root, "cache"), local = { listOf(local to video) }) { emptyList() }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        assertEquals(listOf(meta.id, local.id), ShareClient.list(address, "Tab", "sec").episodes.map { it.id })
        val mine = SavedEpisodes(File(root, "tab"))
        assertEquals(bytes.size.toLong(), ShareClient.download(mine, local, ShareClient.fromPeer(address, "Tab", "sec", local.id), minFree = 0)?.size)
        assertArrayEquals(bytes, mine.file(local.id)!!.readBytes())
        val marks = SeenMarks.write(mapOf(local.id to SeenMarks.Mark(true, 2L), meta.id to SeenMarks.Mark(true, 2L)))
        assertEquals(listOf(meta.id), DeleteWatched.run(store, marks, 10 * DeleteWatched.AFTER_MS))
        assertTrue(video.isFile)
    }

    @Test fun aPartOfAnotherFileIsDroppedAndTheCopyRestarts() {
        val address = hub(saved("pc"), File(root, "none"))
        val mine = SavedEpisodes(File(root, "tab"))
        val part = mine.part(meta.id, meta.ext)
        part.writeBytes(ByteArray(1000) { 9 })
        File(part.path + ".size").writeText("12345")
        val got = ShareClient.download(mine, meta, ShareClient.fromPeer(address, "Tab", "sec", meta.id), minFree = 0)
        assertEquals(bytes.size.toLong(), got?.size)
        assertArrayEquals(bytes, mine.file(meta.id)!!.readBytes())
    }

    @Test fun cancelKeepsThePartAndNoSpaceStops() {
        val address = hub(saved("pc"), File(root, "none"))
        val mine = SavedEpisodes(File(root, "tab"))
        assertNull(ShareClient.download(mine, meta, ShareClient.fromPeer(address, "Tab", "sec", meta.id), { true }, 0))
        assertTrue(mine.list().isEmpty())
        val stop = runCatching { ShareClient.download(mine, meta, ShareClient.fromPeer(address, "Tab", "sec", meta.id), minFree = Long.MAX_VALUE) }
        assertTrue(stop.exceptionOrNull() is NotEnoughSpace)
    }

    @Test fun routesRefuseUnknownIdsAndFoldersOutsideTheList() {
        val dicts = File(root, "yomitan").apply { File(this, "jmdict").mkdirs(); File(this, "jmdict/a.json").writeText("x"); File(this, "other").mkdirs() }
        val address = hub(saved("pc"), dicts)
        for (path in listOf("/share/file?id=..%2Fpc", "/share/file?id=nope", "/share/dict?folder=..", "/share/dict?folder=other", "/share/dict?folder=jmdict%2F..")) {
            assertEquals(path, 404, PeerSync.open(address, path, "Tab", "sec").responseCode)
        }
        assertEquals(403, PeerSync.open(address, "/share/list", "Tab", "wrong").responseCode)
        val c = PeerSync.open(address, "/share/dict?folder=jmdict", "Tab", "sec")
        val zip = File(root, "got.zip").apply { writeBytes(c.inputStream.readBytes()) }
        assertEquals(listOf("a.json"), ZipFile(zip).use { z -> z.entries().toList().map { it.name } })
        assertTrue(SavedEpisodes.safe("..") != ".." && '/' !in SavedEpisodes.safe("a/b"))
    }

    @Test fun deleteWatchedRemovesOnlyEpisodesFinishedADayAgo() {
        val s = saved("a")
        val other = meta.copy(id = "tt123:1:6", number = 6)
        s.part(other.id, other.ext).writeBytes(bytes)
        s.finish(other, s.part(other.id, other.ext))
        val now = 10 * DeleteWatched.AFTER_MS
        val marks = SeenMarks.write(mapOf(meta.id to SeenMarks.Mark(true, now - DeleteWatched.AFTER_MS - 1), other.id to SeenMarks.Mark(true, now - 1000)))
        assertEquals(listOf(meta.id), DeleteWatched.run(s, marks, now))
        assertEquals(listOf(other.id), s.list().map { it.id })
        assertTrue(DeleteWatched.run(s, SeenMarks.write(mapOf(other.id to SeenMarks.Mark(false, 0))), now).isEmpty())
        val again = other.copy(savedAt = now)
        s.part(again.id, again.ext).writeBytes(bytes)
        s.finish(again, s.part(again.id, again.ext))
        assertTrue(DeleteWatched.run(s, SeenMarks.write(mapOf(other.id to SeenMarks.Mark(true, 2L))), now + DeleteWatched.AFTER_MS * 2).isEmpty())
    }

    @Test fun anUpperCaseExtStillListsAndCopyingAgainReplacesTheVideo() {
        val s = SavedEpisodes(File(root, "x"))
        val upper = meta.copy(ext = "MKV")
        s.part(upper.id, upper.ext).writeBytes(bytes)
        s.finish(upper, s.part(upper.id, upper.ext))
        s.part(upper.id, upper.ext).writeBytes(bytes.copyOf(10))
        s.finish(upper, s.part(upper.id, upper.ext))
        assertEquals(10L, s.file(meta.id)!!.length())
        assertTrue(s.remove(meta.id))
    }

    @Test fun theFollowListAddsOwnedDictionariesOnlyForACallerThatAsks() {
        val dicts = File(root, "yomitan").apply { listOf("jmdict", "chars-a").forEach { File(this, it).mkdirs(); File(this, "$it/a.json").writeText("x") } }
        val h = HubServer(HubStore(File(root, "hub.json"), "PC"), 0, InetAddress.getLoopbackAddress())
        h.store.addPeer("Tab", "sec")
        val owned = YomitanDictionaries.Dict("chars-a", "A · characters", "ja", "1", 1, 0, 0, 0, owner = "app.kumahon", key = "chars:a")
        ShareRoutes.add(h, saved("pc"), dicts, File(root, "cache"), { f -> if (f == "chars-a") DictJson.toJson(owned).put(DictFollow.ORIGIN, "Tab") else org.json.JSONObject().put("folder", f) },
            owned = { listOf("chars-a" to "A · characters") }, follow = true) { listOf("jmdict" to "JMdict") }
        h.start()
        server = h
        val address = "127.0.0.1:${h.localPort}"
        val plain = ShareClient.list(address, "Tab", "sec")
        assertEquals(listOf("jmdict"), plain.dicts.map { it.folder })
        assertTrue(plain.follow)
        val wide = ShareClient.list(address, "Tab", "sec", DictFollow.LIST)
        assertEquals(listOf("jmdict", "chars-a"), wide.dicts.map { it.folder })
        assertEquals("Tab", wide.dicts.last().extra!!.getString(DictFollow.ORIGIN))
        assertTrue(DictFollow.wanted(emptyList(), wide.dicts, "Tab", emptySet(), emptySet()).none { it.folder == "chars-a" })
        assertEquals(200, PeerSync.open(address, "/share/dict?folder=chars-a", "Tab", "sec").responseCode)
    }
}
