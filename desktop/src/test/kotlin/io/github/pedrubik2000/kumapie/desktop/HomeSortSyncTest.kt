package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.HomeSort.Sort
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import kumahub.settings.QuickSettings
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.LocalHub
import java.net.InetAddress
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeSortSyncTest {
    @Test
    fun quickSyncCarriesHomeSortsAndContinueWatchingRemovals() {
        val root = Context.dataDir.resolve("prefs").apply { mkdirs() }
        val dir = Files.createTempDirectory(root.toPath(), "home-sort-").toFile()
        val address = "127.0.0.1"
        val hub = LocalHub(dir.resolve("hub/store.json"), "test", SyncProtocol.KUMAPIE,
            port = 47901, bind = InetAddress.getByName(address))
        fun prefs(id: String) = SharedPreferences.open("${dir.name}/$id")
        fun sync(id: String) {
            val p = prefs(id)
            val state = dir.resolve("$id-state.json")
            val host = "$address:${hub.server.localPort}"
            val secret = requireNotNull(hub.store.secretOf(id))
            assertTrue(QuickSettings.exchange(host, id, p.getString(QuickSettings.SINCE, null),
                { p.edit().putString(QuickSettings.SINCE, it).apply() },
                { SettingsSync.outgoing(p, state, id, System.currentTimeMillis()) },
                { SettingsSync.incoming(p, state, it) }
            ) { QuickSettings.http(host, id, secret, it) }, "Quick sync failed for $id")
        }
        try {
            hub.start()
            for (id in listOf("A", "B")) {
                hub.store.addPeer(id, java.util.UUID.randomUUID().toString().replace("-", "").repeat(2))
                sync(id)
            }
            val b = prefs("B")
            assertEquals(Sort.RECENT, HomeSort.watching(b))
            assertEquals(Sort.BEST, HomeSort.planning(b))
            HomeSort.choose(prefs("A"), true, Sort.RATED)
            HomeSort.choose(prefs("A"), false, Sort.SHORTEST)
            sync("A")
            assertEquals(Sort.BEST, HomeSort.planning(b))
            sync("B")
            assertEquals(Sort.RATED, HomeSort.watching(b))
            assertEquals(Sort.SHORTEST, HomeSort.planning(b))
            val episode = Episode("kitsu:7:1", "Episode 1", 1, 1, 1400.0, "", 0, 0, 0, 300.0, resumedAt = 50)
            val show = Show("kitsu:7", "A", "stream", "", listOf(episode), "ja")
            ContinueHidden.hide(prefs("A"), show, episode, now = 100)
            sync("A")
            sync("B")
            assertEquals(mapOf("kitsu:7" to 100L), ContinueHidden.read(b))
            assertEquals(1, ContinueHidden.shown(listOf(show to episode.copy(resumedAt = 101)), ContinueHidden.read(b)).size)
            ContinueHidden.unhide(b, "kitsu:7")
            sync("B")
            sync("A")
            assertEquals(emptyMap(), ContinueHidden.read(prefs("A")))
            println("B after quick sync from A: watching=${HomeSort.watching(b)}, planning=${HomeSort.planning(b)}")
        } finally {
            hub.stop()
            dir.deleteRecursively()
        }
    }
}
