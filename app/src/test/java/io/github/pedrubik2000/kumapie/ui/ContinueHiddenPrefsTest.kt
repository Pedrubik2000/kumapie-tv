package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContinueHiddenPrefsTest {
    private val prefs get() = Settings(RuntimeEnvironment.getApplication()).prefs
    private val e = Episode("a1", "Episode 1", 1, 1, 1400.0, "", 0, 0, 0, null, resumedAt = 50)
    private val show = Show("kitsu:7", "A", "anime", "", listOf(e), "ja")

    @Test fun hideThenUndoIsKeptOnTheDevice() {
        assertEquals(mapOf("kitsu:7" to 55L), ContinueHidden.hide(prefs, show, e, now = 55))
        assertEquals(mapOf("kitsu:7" to 55L), ContinueHidden.read(prefs))
        assertEquals(emptyMap<String, Long>(), ContinueHidden.unhide(prefs, "kitsu:7"))
        assertEquals(emptyMap<String, Long>(), ContinueHidden.read(prefs))
    }

    @Test fun playingTheShowAgainBringsItBack() {
        ContinueHidden.hide(prefs, show, e, now = 55)
        val played = e.copy(resumedAt = 60)
        assertEquals(listOf(played), ContinueHidden.shown(listOf(show to played), ContinueHidden.read(prefs)).map { it.second })
        assertEquals(emptyList<Episode>(), ContinueHidden.shown(listOf(show to e), ContinueHidden.read(prefs)).map { it.second })
    }

    @Test fun olderHistoryArrivingLateDoesNotBringItBack() {
        val hidden = ContinueHidden.hide(prefs, show, e, now = 100)
        assertEquals(0, ContinueHidden.shown(listOf(show to e.copy(resumedAt = 90)), hidden).size)
        assertEquals(1, ContinueHidden.shown(listOf(show to e.copy(resumedAt = 101)), hidden).size)
    }

    @Test fun removalsFromBeforeTheUpdateStayUnlessTheShowWasPlayedSince() {
        prefs.edit().putString("continue_hidden_", """{"kitsu:1":10,"kitsu:2":10,"kitsu:3":0}""")
            .putString("alone_last_kitsu:1", """{"id":"kitsu:1:1","at":10}""").putString("alone_last_kitsu:2", """{"id":"kitsu:2:4","at":20}""").commit()
        assertEquals(mapOf("kitsu:1" to 10L, "kitsu:3" to 0L), ContinueHidden.read(prefs))
        assertEquals(false, prefs.contains("continue_hidden_"))
    }

    @Test fun theNextAiringEpisodeSurvivesTheListsCache() {
        val entry = JSONObject().put("status", "CURRENT").put("progress", 3).put("score", 0).put("media", JSONObject().put("id", 9).put("format", "TV")
            .put("nextAiringEpisode", JSONObject().put("episode", 4).put("airingAt", 1_800_000_000L)))
        val parsed = AniListLists.parse(listOf(entry), mapOf(9 to "99"))
        assertEquals(4 to 1_800_000_000L, parsed.single().let { it.nextEp to it.nextAt })
        prefs.edit().putString(AniListLists.CACHE + "_u", JSONArray(listOf(JSONObject(
            """{"id":9,"kitsu":"99","native":"","romaji":"","cover":"","banner":"","format":"TV","episodes":0,"status":"CURRENT","progress":3,"score":0.0,"average":0,"genres":[],"year":0,"next":4,"nextAt":1800000000}"""))).toString()).commit()
        assertEquals(4 to 1_800_000_000L, AniListLists.cached(prefs, "u").single().let { it.nextEp to it.nextAt })
    }
}
