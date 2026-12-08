package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import io.github.pedrubik2000.kumapie.data.Show
import kotlinx.coroutines.runBlocking
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Settings
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeFocusTest : TvHomeFixture() {
    @Test fun backFromAContinueWatchingCardsTitlePageFocusesThatCard() {
        openReturning()
        openAndComeBack(DOWN, RIGHT, card = "Beta")
    }

    @Test fun theCardStaysFocusedWhenHomeRefreshesWithEqualContentAfterTheReturn() {
        openReturning()
        openAndComeBack(DOWN, RIGHT, card = "Beta")
        tick++
        rule.waitForIdle()
        Thread.sleep(500)
        rule.waitForIdle()
        assertEquals("Beta", focused())
    }

    @Test fun theShowsCardStaysFocusedWhenItsRowNowOffersTheNextEpisode() {
        openReturning()
        openAndComeBack(DOWN, card = "Alpha") {
            showsBody = """{"shows":[${show("a", "Alpha", "anime", episode("a2", 300.0, 200))},${show("b", "Beta", "anime", episode("b1", 500.0, 100))}]}"""
        }
    }

    @Test fun aCardThatIsGoneFallsBackToResumeAndForgetsIt() {
        openReturning()
        press(DOWN, RIGHT)
        assertEquals("Beta", focused())
        press(OK)
        showsBody = """{"shows":[${show("a", "Alpha", "anime", episode("a1", 300.0, 200))}]}"""
        home = true
        rule.waitUntil(5_000) { focused() == RESUME }
        assertEquals(null, memory.last)
    }

    private fun openBody(vararg titles: String) {
        val api = Api("http://127.0.0.1:${server.address.port}")
        allShows = runBlocking { api.shows() }
        body = bodyData(*titles)
        rule.setContent {
            var contentFocused by remember { mutableStateOf(false) }
            val focus = remember { HomeFocus(body?.resume) }
            val first = remember { FocusRequester() }
            Box(Modifier.fillMaxSize().onFocusChanged { contentFocused = it.hasFocus }.focusGroup()) {
                body?.let { HomeBody(it, focus, api, null, first, emptyMap(), {}, { _, _ -> }, {}, {}, {}) { contentFocused } }
            }
        }
        rule.waitUntil(5_000) { focused() == RESUME }
    }

    private var allShows = emptyList<Show>()

    private fun bodyData(vararg t: String) = HomeData(t.map { n -> allShows.first { it.title == n }.let { it to it.episodes.first() } }, emptyList(), false, emptyList())

    @Test fun aLateGoingListDoesNotPullFocusOffACardTheUserSitsOn() {
        openBody("Alpha", "Beta")
        press(DOWN, RIGHT)
        assertEquals("Beta", focused())
        body = bodyData("Alpha", "Beta", "Gamma")
        rule.waitForIdle()
        Thread.sleep(500)
        rule.waitForIdle()
        assertEquals("Beta", focused())
    }

    @Test fun aFocusedCardThatDropsOutOfARefreshLeavesFocusOnTheRemainingCardOrResume() {
        openBody("Alpha", "Beta")
        press(DOWN, RIGHT)
        assertEquals("Beta", focused())
        body = bodyData("Alpha")
        rule.waitUntil(5_000) { focused() in setOf(RESUME, "Alpha") }
    }

    @Test fun aRestoreStopsAsSoonAsTheUserHasMovedOn() {
        val mem = HomeMemory()
        val moved = Spot(1, 1, "y")
        var result: Boolean? = null
        rule.setContent {
            val list = rememberLazyListState()
            LazyColumn(state = list) { items(3) { Box(Modifier.size(20.dp)) } }
            LaunchedEffect(Unit) {
                mem.last = Spot(0, 0, "x")
                val job = launch { result = HomeFocus(null, mem).restore(list) }
                withFrameNanos { }
                mem.last = moved
                job.join()
            }
        }
        repeat(60) { if (result == null) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() } }
        assertEquals(true, result)
        assertEquals(moved, mem.last)
    }

    @Test fun backFromAListCardsTitlePageFocusesThatCard() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openReturning()
        press(DOWN)
        waitForCard("Frieren")
        openAndComeBack(DOWN, card = "Frieren")
    }

    @Test fun backFromTheHeroResumeButtonStillFocusesResume() {
        openReturning()
        press(OK)
        assertEquals(false, home)
        home = true
        rule.waitUntil(5_000) { focused() == RESUME }
    }

    @Test fun resumeIsFocusedWhenHomeOpens() = openHome()

    @Test fun downFromResumeGoesToTheRowUnderIt() {
        openHome()
        press(DOWN)
        assertEquals("Alpha", focused())
    }

    @Test fun withNothingInProgressTheFirstFocusIsFindSomethingToWatchAndOkOpensDiscover() {
        showsBody = """{"shows":[${show("c", "Gamma", "shows", episode("c1", null, 0))}]}"""
        rule.setContent {
            HomeScreen(Api("http://127.0.0.1:${server.address.port}"), Settings(LocalContext.current), "p", onShow = {}, onPlay = { _, _ -> },
                onSettings = {}, onStats = {}, onDiscover = { discoverCalls++ }, lists = { null })
        }
        rule.waitUntil(5_000) { focused() == "FIND SOMETHING TO WATCH" }
        press(OK)
        assertEquals(1, discoverCalls)
    }

    @Test fun downOnTheLastContentRowKeepsTheFocusWhereItIsAndNeverEntersTheRail() {
        openHome()
        repeat(8) { press(Key.DirectionDown.keyCode) }
        val at = focused()
        press(Key.DirectionDown.keyCode)
        assertEquals(at, focused())
        assert(at !in setOf("Home", "Library", "Review", "Stats", "Pedro", "Settings")) { "$at" }
    }

    @Test fun upOnTheHeroKeepsTheFocusOutOfTheRail() {
        openHome()
        press(Key.DirectionUp.keyCode)
        assertEquals(RESUME, focused())
    }

    private fun loginTop() = rule.onNodeWithText("Log in with AniList to see your lists here").fetchSemanticsNode().boundsInRoot.top

    @Test fun theLoginRowAndTheFirstLibraryPosterEachComeBackFromTheRailAndTheLayoutStays() {
        openHome()
        press(DOWN, DOWN)
        assertEquals("LOG IN", focused())
        val top = loginTop()
        press(Key.DirectionLeft.keyCode)
        press(RIGHT)
        assertEquals("LOG IN", focused())
        assertEquals(top, loginTop(), 0.5f)
        press(DOWN)
        var first = focused()
        assert(first != "LOG IN" && first !in RAIL_LABELS) { "$first" }
        repeat(6) {
            press(Key.DirectionLeft.keyCode)
            val now = focused()
            if (now in RAIL_LABELS) return@repeat
            first = now
        }
        assert(focused() in RAIL_LABELS) { "${focused()}" }
        press(RIGHT)
        assertEquals(first, focused())
    }

    private fun openSwappableHome(until: String = RESUME) {
        rule.setContent {
            val settings = Settings(LocalContext.current)
            val t = tick
            HomeScreen(Api("http://127.0.0.1:${server.address.port}"), settings, "p", onShow = {}, onPlay = { _, _ -> }, onSettings = {},
                onStats = {}, onLibrary = {}, onDiscover = {}, lists = { if (t < 0) emptyList() else null })
        }
        rule.waitUntil(5_000) { focused() == until }
    }

    private fun swapTo(user: String, vararg mine: JSONObject) {
        Settings(RuntimeEnvironment.getApplication()).prefs.edit().putString("anilist_user", user)
            .putString(AniListLists.CACHE + "_" + user, JSONArray(mine.toList()).toString()).commit()
        tick++
    }

    private fun hasCard(title: String) = rule.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty()

    @Test fun aRememberedRowThatDisappearsLeavesRightOnTheHeroButton() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openSwappableHome()
        press(DOWN)
        waitForCard("Frieren")
        press(DOWN)
        assertEquals("Frieren", focused())
        press(Key.DirectionLeft.keyCode)
        assert(focused() in RAIL_LABELS) { "${focused()}" }
        swapTo("other", mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        rule.waitUntil(5_000) { !hasCard("Frieren") }
        press(RIGHT)
        rule.waitUntil(5_000) { focused() == RESUME }
        rule.waitUntil(5_000) { hasCard("Alpha") }
        assert(rule.onAllNodesWithText("CONTINUE WATCHING").fetchSemanticsNodes().maxOf { it.boundsInRoot.top } >= 500f)
    }

    @Test fun withNoContinueRowAnEmptiedHomeLeavesRightOnFindSomethingToWatch() {
        showsBody = """{"shows":[${show("c", "Gamma", "shows", episode("c1", null, 0))}]}"""
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28))
        openSwappableHome("Frieren")
        press(Key.DirectionLeft.keyCode)
        assert(focused() in RAIL_LABELS) { "${focused()}" }
        swapTo("other")
        rule.waitUntil(5_000) { !hasCard("Frieren") }
        press(RIGHT)
        rule.waitUntil(5_000) { focused() == "FIND SOMETHING TO WATCH" }
    }

    @Test fun onlyJapaneseShowsSoThereIsNoHeaderLanguageButton() {
        showsBody = """{"shows":[${listOf(
            show("a", "Alpha", "anime", episode("a1", 300.0, 200)),
            show("e", "Epsilon", "shows", episode("e1", null, 0)).replace("\"lang\":\"ja\"", "\"lang\":\"en\""),
        ).joinToString(",")}]}"""
        openHome()
        press(DOWN)
        assertEquals("Alpha", focused())
        rule.onAllNodes(androidx.compose.ui.test.hasText("▾", substring = true)).fetchSemanticsNodes().let { assertEquals(0, it.size) }
        assertEquals(false, hasCard("Epsilon"))
    }

    @Test fun withoutJapaneseShowsTheServerSaysSo() {
        logIn(mine("1", "Frieren", "COMPLETED", progress = 12, episodes = 12))
        showsBody = """{"shows":[${show("e", "Epsilon", "shows", episode("e1", null, 0)).replace("\"lang\":\"ja\"", "\"lang\":\"en\"")}]}"""
        openHome(settle = false)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("No shows on the server yet.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(false, hasCard("Epsilon"))
    }

    @Test fun aRowAboveTheRememberedOneDisappearingStillReturnsToTheSameRow() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12),
            mine("3", "Kaiju", "PLANNING", progress = 0, episodes = 12))
        openSwappableHome()
        press(DOWN)
        waitForCard("Frieren")
        press(DOWN, DOWN)
        val planned = focused()
        assertEquals("Dandadan", planned)
        press(Key.DirectionLeft.keyCode)
        assert(focused() in RAIL_LABELS) { "${focused()}" }
        swapTo("other", mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12), mine("3", "Kaiju", "PLANNING", progress = 0, episodes = 12))
        rule.waitUntil(5_000) { !hasCard("Frieren") }
        press(RIGHT)
        assertEquals(planned, focused())
    }

    @Test fun leftFromTheSecondRowThenRightLandsOnThatRowsCard() {
        openHome()
        press(DOWN)
        assertEquals("Alpha", focused())
        press(Key.DirectionLeft.keyCode)
        assertEquals("Home", focused())
        press(RIGHT)
        assertEquals("Alpha", focused())
    }

    @Test fun aFocusedRailItemPutsItsNameInTheHintLineAndTheContentGivesItsHintBack() {
        openHome()
        rule.onNodeWithContentDescription("Stats").requestFocus()
        rule.waitForIdle()
        assertEquals("OK Stats", Hints.line())
        rule.onNodeWithContentDescription("Home").requestFocus()
        rule.waitForIdle()
        assertEquals("Home", Hints.line())
        press(RIGHT)
        assertEquals("OK Choose · ▼ Rows", Hints.line())
    }

    @Test fun theHintLineFollowsTheFocusFromTheHeroToACover() {
        openHome()
        assertEquals("OK Choose · ▼ Rows", Hints.line())
        press(DOWN)
        assertEquals("OK Open · Hold OK More", Hints.line())
    }

    private fun openEmptyHome() {
        showsBody = """{"shows":[${show("c", "Gamma", "shows", episode("c1", null, 0))}]}"""
        rule.setContent {
            HomeScreen(Api("http://127.0.0.1:${server.address.port}"), Settings(LocalContext.current), "p", onShow = {}, onPlay = { _, _ -> },
                onSettings = {}, onStats = {}, onDiscover = { discoverCalls++ }, lists = { null })
        }
        rule.waitUntil(5_000) { focused() == "FIND SOMETHING TO WATCH" }
    }

    @Test fun downFromFindSomethingToWatchReachesTheLoginButtonWhenLoggedOut() {
        openEmptyHome()
        press(DOWN)
        rule.waitUntil(5_000) { focused() == "LOG IN" }
    }

    @Test fun downFromFindSomethingToWatchReachesTheRowBelowWhenLoggedIn() {
        Settings(RuntimeEnvironment.getApplication()).prefs.edit().putString("anilist_token", "t").putString("anilist_user", "pedro").commit()
        openEmptyHome()
        press(DOWN)
        rule.waitUntil(5_000) { focused().let { it != null && it != "FIND SOMETHING TO WATCH" } }
    }

    @Test fun withoutATokenTheLoginLineTakesTheAniListRows() {
        openHome()
        press(DOWN)
        rule.onNodeWithText("Log in with AniList to see your lists here").assertExists()
        rule.onNodeWithText("LOG IN").assertExists()
        rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        rule.onAllNodesWithText("PLANNING ON ANILIST").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test fun theLibraryRoundButtonOpensItsScreen() {
        openHome()
        rule.onNodeWithContentDescription("Library").requestFocus()
        press(OK)
        rule.waitUntil(5_000) { screen == "library" }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Nothing played yet").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(5_000) { focused() == "Log in" }
    }

    @Test fun backInTheRowsGoesUpToResume() {
        openHome()
        press(DOWN, DOWN, RIGHT)
        assert(focused() != RESUME)
        press(BACK)
        rule.waitUntil(2_000) { focused() == RESUME }
    }

    @Test fun rightFromARoundButtonGoesToThePage() {
        openHome()
        rule.onNodeWithContentDescription("Stats").requestFocus()
        rule.waitForIdle()
        assertEquals("Stats", focused())
        press(RIGHT)
        assertEquals(RESUME, focused())
    }

    @Test fun leftFromTheContentLandsOnTheHomeItemOfTheRail() {
        openHome()
        press(Key.DirectionLeft.keyCode)
        assertEquals("Home", focused())
    }

    @Test fun backFromStatsFocusesItsRoundButton() {
        openHome()
        rule.onNodeWithContentDescription("Stats").requestFocus()
        press(OK)
        assertEquals(false, home)
        home = true
        runCatching { rule.waitUntil(5_000) { focused() == "Stats" } }
        assertEquals("Stats", focused())
    }

    @Test fun aNotAiredYetCardSitsAfterThePlayableOnesAndOpensItsTitlePage() {
        logIn(mine("1", "Alpha", "CURRENT", progress = 0, episodes = 12, next = 1, nextAt = System.currentTimeMillis() / 1000 + 3 * 86400))
        showsBody = """{"shows":[${show("kitsu:1", "Alpha", "stream", episode("a1", 300.0, 200))},${show("b", "Beta", "anime", episode("b1", 500.0, 100))}]}"""
        rule.setContent {
            HomeScreen(Api("http://127.0.0.1:${server.address.port}"), Settings(LocalContext.current), "p", onShow = { opened = "show:" + it.id },
                onPlay = { s, _ -> opened = "play:" + s.id }, onDiscovered = { opened = "found:" + it.id }, onSettings = {}, onStats = {}, lists = { null })
        }
        rule.waitUntil(5_000) { focused() == RESUME }
        rule.onNodeWithText("COMING SOON").assertExists()
        press(DOWN)
        assertEquals("Beta", focused())
        press(RIGHT)
        assertEquals("Alpha", focused())
        press(OK)
        assertEquals("found:kitsu:1", opened)
    }
}
