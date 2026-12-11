package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Found
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class EpisodeSourceTest {
    private val root = Files.createTempDirectory("source").toFile()
    private val store = SavedEpisodes(root)
    private val title = Found("kitsu:7", "series", "Show", "", "")
    private val asked = mutableListOf<String>()
    private var listing = emptyMap<String, SavedEpisodes.Meta>()
    private var paired = true
    private val remembered = mutableMapOf<String, Map<String, String>>()

    private val peer = object : EpisodeSource.Peer {
        override suspend fun listed(fresh: Boolean): Map<String, SavedEpisodes.Meta> { asked += "list $fresh"; return listing }
        override fun fileUrl(id: String) = "http://hub:1/share/file?id=$id".takeIf { paired }
    }

    private fun source(withPeer: Boolean = true) = EpisodeSource(store, peer.takeIf { withPeer }, { remembered[it] }, { f, id, name ->
        asked += "rd ${f.id} $id $name"
        mapOf("id" to id, "url" to "https://rd/$id")
    }) { "file:${it.name}" }

    private fun save(id: String) = SavedEpisodes.Meta(id, "kitsu:7", "Show", 1, 0, 1L, "mkv").let { m -> store.part(id, "mkv").writeText("x"); store.finish(m, store.part(id, "mkv")) }

    private fun meta(id: String) = SavedEpisodes.Meta(id, "kitsu:7", "Show", 1, 0, 1L, "mkv")

    private fun find(id: String) = runBlocking { source().let { it.find(title, it.query(title, id, "Show 1")) } }

    @After fun clean() { root.deleteRecursively() }

    @Test fun theQueryIsBuiltOnce() =
        assertEquals(mapOf("lang" to "ja", "type" to "series", "id" to "kitsu:7:1", "title" to "Show 1", "show" to "Show", "file" to ""), source().query(title, "kitsu:7:1", "Show 1"))

    @Test fun savedHereWinsWithoutAskingThePeer() {
        save("kitsu:7:1")
        listing = mapOf("kitsu:7:1" to meta("kitsu:7:1"))
        assertEquals("file:video.mkv", find("kitsu:7:1")?.get("url"))
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun thenThePeerWhenItsCachedListingHasIt() {
        listing = mapOf("kitsu:7:2" to meta("kitsu:7:2"))
        remembered["kitsu:7:2"] = mapOf("url" to "https://old")
        assertEquals("http://hub:1/share/file?id=kitsu:7:2", find("kitsu:7:2")?.get("url"))
        assertEquals(listOf("list false"), asked)
    }

    @Test fun thenTheRememberedFileButNeverOurOwnOrPeerUrls() {
        remembered["kitsu:7:3"] = mapOf("url" to "https://old")
        assertEquals("https://old", find("kitsu:7:3")?.get("url"))
        remembered["kitsu:7:3"] = mapOf("url" to "http://hub:1/share/file?id=kitsu:7:3")
        assertEquals("https://rd/kitsu:7:3", find("kitsu:7:3")?.get("url"))
        remembered["kitsu:7:3"] = mapOf("url" to "file:/x.mkv")
        assertEquals("https://rd/kitsu:7:3", find("kitsu:7:3")?.get("url"))
    }

    @Test fun thenRealDebridWithTheTitleAndName() {
        listing = mapOf("kitsu:7:4" to meta("kitsu:7:4"))
        paired = false
        assertEquals("https://rd/kitsu:7:4", find("kitsu:7:4")?.get("url"))
        assertEquals(listOf("list false", "rd kitsu:7 kitsu:7:4 Show 1"), asked)
    }

    @Test fun nearbyNeverAsksRealDebridAndNoPeerMeansNoListing() {
        assertNull(runBlocking { source(withPeer = false).let { it.nearby(it.query(title, "kitsu:7:5", "Show 5")) } })
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun aFailedSavedOrPeerUrlFallsBackToTheRememberedFileThenRealDebrid() {
        val failed = mapOf("id" to "kitsu:7:6", "type" to "series", "show" to "Show", "title" to "Show 6", "url" to "http://hub:1/share/file?id=kitsu:7:6")
        assertEquals("https://rd/kitsu:7:6", runBlocking { source().after(failed) }?.get("url"))
        assertEquals(listOf("rd kitsu:7 kitsu:7:6 Show 6"), asked)
        remembered["kitsu:7:6"] = mapOf("url" to "https://old")
        assertEquals("https://old", runBlocking { source().after(failed + ("url" to "file:/a.mkv")) }?.get("url"))
        assertNull(runBlocking { source().after(failed + ("url" to "https://rd/other")) })
    }
}
