package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvLibraryInProgressTest {
    @get:Rule val rule = createComposeRule()

    private val settings get() = Settings(RuntimeEnvironment.getApplication())

    private val discovery = object : Discovery {
        override suspend fun board() = emptyList<Pair<String, List<Found>>>()
        override suspend fun discover(q: String) = emptyList<Found>()
        override suspend fun discoverMeta(type: String, id: String) = JSONObject()
        override suspend fun discoverStreams(type: String, id: String) = JSONArray()
        override suspend fun saved() = emptyList<Found>()
        override suspend fun save(title: Found, on: Boolean) = emptyList<Found>()
        override suspend fun seen(id: String, on: Boolean) = Unit
    }

    private fun mine(id: Int, name: String, status: String, progress: Int) = JSONObject()
        .put("id", id).put("kitsu", "$id").put("native", name).put("romaji", name).put("cover", "/c/$id.jpg").put("banner", "")
        .put("format", "TV").put("episodes", 12).put("status", status).put("progress", progress).put("score", 0.0)
        .put("average", 80).put("genres", JSONArray(listOf("Adventure"))).put("year", 2023)

    @Before fun open() {
        LibraryMemory.forget()
        val lists = listOf(mine(1, "Frieren", "CURRENT", 3), mine(2, "Bocchi", "CURRENT", 0), mine(3, "Lupin", "COMPLETED", 12))
        settings.prefs.edit().putString("anilist_token", "t").putString("anilist_user", "pedro")
            .putString(AniListLists.CACHE + "_pedro", JSONArray(lists).toString()).commit()
        rule.setContent {
            LibraryScreen(discovery, settings, onHome = {}, onDiscover = {}, onReview = {}, onSettings = {}, onOpen = {}, jiten = null,
                read = { prefs, user, _, _, _ -> AniListLists.cached(prefs, user) })
        }
        waitText("Watching · 2 titles")
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun has(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitText(text: String) = rule.waitUntil(5_000) { has(text) }

    private fun hasCard(title: String) = rule.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty()

    private fun openCompleted() {
        rule.onNodeWithText("Completed").requestFocus()
        press(Key.DirectionCenter)
    }

    @Test fun onCompletedItGoesToWatchingAndKeepsTheFocusOnTheRow() {
        openCompleted()
        waitText("Completed · 1 title")
        rule.onNodeWithText("Show only").requestFocus()
        press(Key.DirectionRight)
        waitText("Watching · 1 of 2 shown")
        assertTrue(hasCard("Frieren"))
        assertFalse(hasCard("Lupin"))
        rule.onNodeWithText("Show only").assertIsFocused()
    }

    @Test fun openingCompletedTurnsItOff() {
        rule.onNodeWithText("Show only").requestFocus()
        press(Key.DirectionRight)
        waitText("Watching · 1 of 2 shown")
        openCompleted()
        waitText("Completed · 1 title")
        assertTrue(hasCard("Lupin"))
        assertFalse(settings.library.inProgress)
    }
}
