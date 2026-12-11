package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.nio.file.Files

class ShareRelayTest {
    private val root = Files.createTempDirectory("relay").toFile()
    private val bytes = ByteArray(300_000) { (it * 7 % 251).toByte() }
    private val onPc = SavedEpisodes.Meta("tt1:1:1", "tt1", "Show", 1, 0, 1L, "mkv")
    private val onTab = onPc.copy(id = "tt1:1:2", number = 2)
    private val onPhone = onPc.copy(id = "tt1:1:3", number = 3)
    private val servers = ArrayList<HubServer>()

    @After fun done() { servers.forEach { it.stop() }; root.deleteRecursively() }

    private fun saved(dir: String, vararg metas: SavedEpisodes.Meta) = SavedEpisodes(File(root, dir)).also { s ->
        metas.forEach { m -> s.part(m.id, m.ext).writeBytes(bytes); s.finish(m.copy(size = bytes.size.toLong()), s.part(m.id, m.ext)) }
    }

    private fun server(name: String, ip: String, port: Int, label: String, store: SavedEpisodes, peers: Map<String, String>, relayPort: Int = HubServer.PORT): HubServer {
        val h = HubServer(HubStore(File(root, "$name.json"), name), port, InetAddress.getByName(ip))
        peers.forEach { (n, s) -> h.store.addPeer(n, s) }
        ShareRoutes.add(h, store, File(root, "none"), File(root, "cache-$name"), label = label, relay = ShareRelay(h.store, relayPort)) { emptyList() }
        h.start()
        servers += h
        return h
    }

    private fun setup(): Pair<HubServer, String> {
        val tab = server("Tab", "127.0.0.2", 0, "Pedro's Tab", saved("tab", onTab), mapOf("PC" to "secT"))
        val port = tab.localPort
        server("Phone", "127.0.0.3", port, "Pixel 8a", saved("phone", onPhone, onPc), mapOf("PC" to "secP"))
        val pc = server("PC", "127.0.0.1", 0, "PC", saved("pc", onPc), mapOf("Tab" to "secT", "Phone" to "secP", "TV" to "secV"), port)
        pc.store.seen("Tab", "127.0.0.2")
        pc.store.seen("Phone", "127.0.0.3")
        pc.store.seen("TV", "127.0.0.4")
        return pc to "127.0.0.1:${pc.localPort}"
    }

    @Test fun theHubListsItsOwnThenEveryOtherDeviceButTheCaller() {
        val (pc, address) = setup()
        val got = ShareClient.list(address, "Tab", "secT").episodes
        assertEquals(listOf(onPc.id, onPhone.id), got.map { it.id })
        assertEquals("" to "", got[0].device to got[0].label)
        assertEquals("Phone" to "Pixel 8a", got[1].device to got[1].label)
        assertEquals("Pixel 8a", SharePick.badge(got[1]))
        pc.store.seen("Tab", "127.0.0.2")
        assertEquals(setOf(onTab.id, onPhone.id, onPc.id), ShareRelay(pc.store, servers[0].localPort).others(null).map { it.id }.toSet())
        assertEquals(listOf(onPc.id), ShareClient.list(address, "Phone", "secP", "/share/list?own=1").episodes.map { it.id })
    }

    @Test fun aDeviceThatNeverAnswersCostsTheListAtMostTheDeadline() {
        val (_, address) = setup()
        java.net.ServerSocket(servers[0].localPort, 50, InetAddress.getByName("127.0.0.4")).use {
            val t0 = System.nanoTime()
            val got = ShareClient.list(address, "Tab", "secT").episodes.map { it.id }
            assertTrue((System.nanoTime() - t0) / 1_000_000 < 2_000)
            assertEquals(listOf(onPc.id, onPhone.id), got)
        }
    }

    @Test fun aFileFromAnotherDeviceStreamsThroughTheHubAndResumes() {
        val (_, address) = setup()
        val mine = SavedEpisodes(File(root, "tab-copy"))
        mine.part(onPhone.id, onPhone.ext).writeBytes(bytes.copyOf(1000))
        val got = ShareClient.download(mine, onPhone.copy(device = "Phone", label = "Pixel 8a"), ShareClient.fromPeer(address, "Tab", "secT", onPhone.id, "Phone"), minFree = 0)
        assertEquals(bytes.size.toLong(), got?.size)
        assertEquals("", got?.device)
        assertArrayEquals(bytes, mine.file(onPhone.id)!!.readBytes())
        assertTrue(mine.list().single().device.isEmpty())
        for (path in listOf(SharePick.filePath(onTab.id, "Tab"), SharePick.filePath(onPhone.id, "Nobody"), SharePick.filePath("nope", "Phone"))) {
            assertEquals(path, 404, PeerSync.open(address, path, "Tab", "secT").responseCode)
        }
    }
}
