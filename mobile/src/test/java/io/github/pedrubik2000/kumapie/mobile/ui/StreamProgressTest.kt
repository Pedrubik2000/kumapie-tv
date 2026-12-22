package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.streamQuery
import io.github.pedrubik2000.kumapie.lang.StreamsMerge
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land")
class StreamProgressTest {
    @get:Rule val rule = createComposeRule()

    @Test fun reconnectWhileHomeIsVisible() {
        val settings = Settings(RuntimeEnvironment.getApplication())
        val prefs = settings.prefs
        val addons = Addons(emptyList(), prefs)
        val id = "kitsu:50021"
        val nine = "$id:9"
        val ten = "$id:10"
        prefs.edit().putString("alone_saved", """[{"id":"$id","type":"series","name":"Test","name_ja":"Test"}]""")
            .putString("alone_last_$id", """{"id":"$nine","at":100}""")
            .putFloat("alone_len_$nine", 1440f).putFloat("alone_pos_$nine", 416f).commit()
        val stale = StreamsMerge.json(StreamsMerge.mine(prefs))
        val page = TitlePage(addons, Found(id, "series", "Test", "", ""))
        page.meta = JSONObject("""{"episodes":[{"id":"$nine","number":9},{"id":"$ten","number":10}]}""")
        var played: String? = null
        rule.setContent {
            FollowProgress(page, prefs)
            val streams = rememberStreams(addons, settings, "ja")
            ContinueHidden.row(emptyList(), streams, emptyMap(), emptyList()).firstOrNull()?.let { (s, e) ->
                Hero(null, s, e, {}, { played = streamQuery(s, e)["id"] }, {}, {}, {})
            }
        }
        fun waitFor(label: String) = rule.waitUntil(10_000) { rule.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty() }
        fun sync(data: JSONObject) = rule.runOnIdle { StreamsMerge.write(prefs, StreamsMerge.streams(StreamsMerge.mine(prefs), data)) }
        waitFor("Episode 9 · 17 min left")
        rule.onNodeWithText("RESUME").performClick()
        assertEquals(nine, played)
        val pc = JSONObject(stale.toString()).put("alone_last_$id", """{"id":"$nine","at":200}""")
            .put("alone_seen", org.json.JSONArray().put(nine)).put("alone_marks", """{"$nine":[1,200000]}""")
        sync(pc)
        waitFor("Episode 10 · Up next")
        sync(stale)
        rule.onNodeWithText("Episode 10 · Up next").assertExists()
        rule.onNodeWithText("RESUME").performClick()
        assertEquals(ten, played)
        assertEquals(true, page.episodes.first().getBoolean("watched"))
        assertEquals(ten, page.next?.getString("id"))
    }
}
