package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.AnimeLink
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnimeLinkTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs
    private val media = JSONObject("{\"id\":7,\"idMal\":70,\"format\":\"TV\",\"title\":{\"romaji\":\"r\",\"native\":\"n\"},\"startDate\":{\"year\":2012}}")

    @Test fun onlyAnAnimeLinkGivesAnId() {
        assertEquals(154587, AnimeLink.id("kumapie://anime/154587"))
        assertEquals(7, AnimeLink.id("kumapie-debug://anime/7/"))
        for (bad in listOf(null, "", "kumapie://anime/", "kumapie://anime/0", "kumapie://anime/abc", "kumapie://anime/99999999999", "kumapie://anilist-auth#access_token=1", "https://anime/7", "--tray"))
            assertNull(bad, AnimeLink.id(bad))
    }

    @Test fun anAnimeOffTheListIsAskedByIdAndGetsItsKitsuPage() = runBlocking {
        val found = AnimeLink.anime(7, prefs, "", { v -> assertEquals(7, v.getInt("id")); JSONObject().put("Media", media) }, { id, mal, _ -> assertEquals(7 to 70, id to mal); "42" })
        assertEquals(listOf("42", "n", "2012"), found?.let { listOf(it.kitsuId, it.native, it.year.toString()) })
    }

    @Test fun anAnimeOnTheListNeedsNoNetwork() = runBlocking {
        val entry = JSONObject().put("status", "CURRENT").put("media", media)
        AniListLists.refresh(prefs, "me", "", { JSONObject().put("MediaListCollection", JSONObject().put("lists", org.json.JSONArray().put(JSONObject().put("entries", org.json.JSONArray().put(entry))))) }, { _, _ -> mapOf(7 to "42") })
        assertEquals("42", AnimeLink.anime(7, prefs, "me", { error("network") }, { _, _, _ -> error("network") })?.kitsuId)
    }

    @Test fun unknownIsNullButANetworkFaultIsThrown() {
        assertNull(runBlocking { AnimeLink.anime(7, prefs, "", { throw AniList.Failed(404, "Not Found.") }) })
        assertNull(runBlocking { AnimeLink.anime(7, prefs, "", { JSONObject().put("Media", media) }, { _, _, _ -> null }) })
        assertThrows(java.io.IOException::class.java) { runBlocking { AnimeLink.anime(7, prefs, "", { throw java.io.IOException("offline") }) } }
    }
}
