package io.github.pedrubik2000.kumapie.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.TitlePage
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvTitleBadgeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val title = Found("kitsu:5", "series", "Alpha", "/p/alpha.jpg", "2020")

    private val discovery = object : Discovery {
        override suspend fun board() = emptyList<Pair<String, List<Found>>>()
        override suspend fun discover(q: String) = emptyList<Found>()
        override suspend fun discoverMeta(type: String, id: String) = JSONObject().put("episodes", JSONArray((1..3).map {
            JSONObject().put("id", "kitsu:5:$it").put("number", it).put("watched", it == 1)
        }))
        override suspend fun discoverStreams(type: String, id: String) = JSONArray()
        override suspend fun saved() = emptyList<Found>()
        override suspend fun save(title: Found, on: Boolean) = emptyList<Found>()
        override suspend fun seen(id: String, on: Boolean) = Unit
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun press(k: Key) {
        rule.onRoot().performKeyInput { pressKey(k) }
        rule.waitForIdle()
    }

    @Test fun aPeerBadgeShowsOnItsTileAndRightLeftStayOnTheTiles() {
        val page = TitlePage(discovery, title)
        runBlocking { page.load() }
        val focus = TitleFocus()
        rule.setContent { EpisodeRow(page, false, focus, {}, {}, Modifier, peer = listOf("kitsu:5:2", "kitsu:5:3").associateWith { io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta(it, "kitsu:5", "Show", 2, 1, 1, "mkv") }) }
        rule.waitForIdle()
        assertEquals(2, rule.onAllNodesWithText("Main kumapie", ignoreCase = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.runOnIdle { focus.episodes.requestFocus() }
        rule.waitUntil(5_000) { focused() == "Episode 2" }
        press(Key.DirectionRight)
        assertEquals("Episode 3", focused())
        press(Key.DirectionLeft)
        assertEquals("Episode 2", focused())
    }
}
