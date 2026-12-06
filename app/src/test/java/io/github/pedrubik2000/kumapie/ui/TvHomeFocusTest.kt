package io.github.pedrubik2000.kumapie.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.JitenApi
import io.github.pedrubik2000.kumapie.lang.JitenHttp
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import io.github.pedrubik2000.kumapie.lang.JitenStore
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeFocusTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var server: HttpServer

    @Before fun startServer() {
        takeRailLast()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x ->
            val body = if (x.requestURI.path == "/api/tv/shows") showsBody.toByteArray() else ByteArray(0)
            x.sendResponseHeaders(if (body.isEmpty()) 404 else 200, if (body.isEmpty()) -1 else body.size.toLong())
            x.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After fun stopServer() = server.stop(0)

    private var showsBody = SHOWS
    private var discoverCalls = 0
    private var home by mutableStateOf(true)
    private var screen by mutableStateOf("home")
    private var tick by mutableStateOf(0)

    private fun openHome(queue: JitenQueue? = null, settle: Boolean = true) {
        rule.setContent {
            val settings = Settings(LocalContext.current)
            if (screen == "library") LibraryScreen(Api("http://127.0.0.1:${server.address.port}"), settings, onHome = { screen = "home" }, onDiscover = {}, onReview = {}, onSettings = {}, onOpen = {})
            else if (home) HomeScreen(Api("http://127.0.0.1:${server.address.port}"), settings, "p",
                onShow = {}, onPlay = { _, _ -> }, onSettings = {}, onStats = { home = false },
                onLibrary = { screen = "library" }, onDiscover = { discoverCalls++ }, jiten = queue, lists = { null })
        }
        if (settle) rule.waitUntil(5_000) { focused() == RESUME }
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.Text)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    }

    private fun press(vararg keys: Long) = keys.map(::Key).forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun logIn(vararg mine: JSONObject) {
        val settings = Settings(RuntimeEnvironment.getApplication())
        settings.prefs.edit().putString("anilist_token", "t").putString("anilist_user", "pedro")
            .putString(AniListLists.CACHE + "_pedro", JSONArray(mine.toList()).toString()).commit()
        val covers = RuntimeEnvironment.getApplication().getSharedPreferences("backdrops_kitsu", 0).edit()
        mine.forEach { covers.putString("kitsu:" + it.getString("kitsu"), "/b/${it.getString("kitsu")}.jpg") }
        covers.commit()
    }

    private fun queueWith(vararg values: Pair<String, TitleDifficulty>): JitenQueue {
        val store = JitenStore(File(RuntimeEnvironment.getApplication().cacheDir, "jiten-test-${System.nanoTime()}.json"))
        values.forEachIndexed { i, (kitsu, d) -> store.linkKitsu(kitsu, 100 + i); store.put(100 + i, d) }
        return JitenQueue(store, JitenApi(JitenHttp), resolve = { null }, idle = { false })
    }

    private fun waitForCard(title: String) = rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty() }

    private val memory = HomeMemory()

    private fun openReturning() {
        rule.setContent {
            val settings = Settings(LocalContext.current)
            val t = tick
            if (home) HomeScreen(Api("http://127.0.0.1:${server.address.port}"), settings, "p", onShow = { opened = "show:" + it.id }, onPlay = { _, _ -> home = false },
                onSettings = {}, onStats = {}, onLibrary = {}, onDiscover = {}, onDiscovered = { home = false },
                lists = { if (t < 0) emptyList() else null }, memory = memory)
        }
        rule.waitUntil(5_000) { focused() == RESUME }
    }

    private fun openAndComeBack(vararg to: Long, card: String, meanwhile: () -> Unit = {}) {
        press(*to)
        assertEquals(card, focused())
        press(OK)
        assertEquals(false, home)
        meanwhile()
        home = true
        rule.waitUntil(5_000) { focused() == card }
    }

    @Test fun backFromAContinueWatchingCardsTitlePageFocusesThatCard() {
        openReturning()
        openAndComeBack(DOWN, RIGHT, card = "Beta")
        rule.onNodeWithText("CONTINUE WATCHING · 2 OF 2").assertExists()
    }

    private fun focusedLeft() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot.left

    @Test fun backFromACardLeavesItsRowScrolledWhereItWas() {
        showsBody = """{"shows":[${listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon").mapIndexed { i, n -> show("s$i", n, "anime", episode("e$i", 300.0, 500L - i)) }.joinToString(",")}]}"""
        openReturning()
        press(DOWN, RIGHT, RIGHT)
        assertEquals("Gamma", focused())
        val left = focusedLeft()
        openAndComeBack(card = "Gamma")
        rule.waitForIdle()
        assertEquals("the cards before it went under the rail", left, focusedLeft())
        press(RIGHT, RIGHT)
        assertEquals("Epsilon", focused())
        val scrolled = focusedLeft()
        openAndComeBack(card = "Epsilon")
        rule.waitForIdle()
        assertEquals(scrolled, focusedLeft())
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

    private var body by mutableStateOf<HomeData?>(null)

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
        waitForCard("Frieren")
        openAndComeBack(DOWN, DOWN, card = "Frieren")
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

    @Test fun downFromResumeShowsThatTitleInTheHeroWithoutButtons() {
        openHome()
        press(DOWN)
        rule.onNodeWithText("▶  RESUME").assertDoesNotExist()
        rule.onNodeWithText("EPISODES").assertDoesNotExist()
        rule.onNodeWithText("CONTINUE WATCHING · 1 OF 2").assertExists()
        press(RIGHT)
        assertEquals("Beta", focused())
        rule.onNodeWithText("CONTINUE WATCHING · 2 OF 2").assertExists()
    }

    @Test fun upFromTheFirstRowReturnsToResumeAndTheButtonsComeBack() {
        openHome()
        press(DOWN, RIGHT, UP)
        assertEquals(RESUME, focused())
        rule.onNodeWithText("EPISODES").assertExists()
        assertEquals(2, rule.onAllNodesWithText("CONTINUE WATCHING").fetchSemanticsNodes().size)
    }

    @Test fun downAgainLandsInWatchingOnAniListWithTheFactChips() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        waitForCard("Frieren")
        press(DOWN, DOWN)
        assertEquals("Frieren", focused())
        assertEquals(2, rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().size)
        rule.onNodeWithText("On AniList: Watching").assertExists()
        assert(rule.onAllNodesWithText("Ep 11/28").fetchSemanticsNodes().size >= 2)
        rule.onNodeWithText("AniList 90").assertExists()
        rule.onNodeWithText("▶  RESUME").assertDoesNotExist()
        press(DOWN)
        assertEquals("Dandadan", focused())
        rule.onNodeWithText("PLANNING ON ANILIST · NOT STARTED").assertExists()
    }

    @Test fun aCardWithADifficultyShowsItsPercentAndOneWithoutShowsNone() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "CURRENT", progress = 3, episodes = 12))
        openHome(queueWith("1" to TitleDifficulty(2.7, 9, null, null)))
        waitForCard("Frieren")
        press(DOWN, DOWN)
        rule.onAllNodesWithText("54%").fetchSemanticsNodes().let { assertEquals(1, it.size) }
        val tags = rule.onAllNodes(SemanticsMatcher("a percent tag") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { Regex("""\d+%""").matches(it.text) } == true
        }).fetchSemanticsNodes()
        assertEquals(1, tags.size)
    }

    @Test fun theFocusedRowsHeadingSitsBelowTheHero() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        waitForCard("Frieren")
        press(DOWN, DOWN)
        rule.waitForIdle()
        val heroBottom = 250 * 2f
        rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
        press(DOWN)
        rule.waitForIdle()
        rule.onAllNodesWithText("PLANNING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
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
        waitForCard("Frieren")
        press(DOWN, DOWN)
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
        waitForCard("Frieren")
        press(DOWN, DOWN, DOWN)
        val planned = focused()
        assert(planned == "Dandadan" || planned == "Kaiju") { "$planned" }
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

    @Test fun theLoginLineSitsBelowTheHeroWhenFocused() {
        openHome()
        press(DOWN, DOWN)
        rule.waitForIdle()
        assertEquals("LOG IN", focused())
        rule.onNodeWithText("Log in with AniList to see your lists here").fetchSemanticsNode().boundsInRoot.let { assert(it.top >= 250 * 2f) { "line at ${it.top}" } }
    }

    @Test fun withoutATokenTheLoginLineTakesTheAniListRows() {
        openHome()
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

    private fun holdOk() {
        rule.onRoot().performKeyInput { keyDown(Key(OK)); advanceEventTime(1000); keyUp(Key(OK)) } // the menu opens on the release
        rule.waitForIdle()
    }

    private fun focusedIsRemove() = focused()?.contains("Remove from Continue watching") == true

    private fun openRemoveMenu(vararg to: Long, card: String) {
        openReturning()
        press(*to)
        assertEquals(card, focused())
        holdOk()
        rule.waitUntil(5_000) { focusedIsRemove() }
    }

    @Test fun holdingOkOnAContinueCardOpensTheMenuWithRemoveFocused() {
        openRemoveMenu(DOWN, RIGHT, card = "Beta")
        rule.onNodeWithText("Cancel").assertExists()
        rule.onNodeWithText("Open title page").assertExists()
    }

    @Test fun backInTheMenuCancelsAndFocusStaysOnTheCard() {
        openRemoveMenu(DOWN, RIGHT, card = "Beta")
        press(BACK)
        rule.waitUntil(5_000) { focused() == "Beta" }
        rule.onAllNodesWithText("Cancel").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        assertEquals(false, Settings(RuntimeEnvironment.getApplication()).prefs.contains("continue_hidden_p"))
    }

    @Test fun cancelInTheMenuLeavesTheCardInTheRow() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(DOWN, DOWN, DOWN, OK)
        rule.waitUntil(5_000) { focused() == "Alpha" }
        rule.onAllNodesWithContentDescription("Beta").fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test fun changePictureOpensTheBandAndBackLeavesThePictureAlone() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(DOWN, DOWN, OK)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("CHANGE PICTURE").fetchSemanticsNodes().isNotEmpty() }
        press(RIGHT, BACK)
        rule.waitUntil(5_000) { focused() == "Alpha" }
        assertEquals(0, rule.onAllNodesWithText("CHANGE PICTURE").fetchSemanticsNodes().size)
        assertEquals(false, RuntimeEnvironment.getApplication().getSharedPreferences("backdrops_kitsu", 0).all.keys.any { it.startsWith(" chosen ") })
    }

    @Test fun removeTakesTheCardOutAndFocusGoesToTheNextOne() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(OK)
        rule.waitUntil(5_000) { focused() == "Beta" }
        rule.onAllNodesWithContentDescription("Alpha").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        rule.onNodeWithText("Alpha removed from Continue watching").assertExists()
        assertEquals(true, Settings(RuntimeEnvironment.getApplication()).prefs.contains("continue_hidden_p"))
    }

    @Test fun removingTheLastCardFocusesThePreviousOne() {
        openRemoveMenu(DOWN, RIGHT, card = "Beta")
        press(OK)
        rule.waitUntil(5_000) { focused() == "Alpha" }
    }

    @Test fun okWhileTheToastShowsUndoesAndFocusesTheCardAgain() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(OK)
        rule.waitUntil(5_000) { focused() == "Beta" }
        press(OK)
        rule.waitUntil(5_000) { focused() == "Alpha" }
        rule.onAllNodesWithText("Alpha removed from Continue watching").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        assertEquals(1, rule.onAllNodesWithContentDescription("Beta").fetchSemanticsNodes().size)
        assertEquals("{}", Settings(RuntimeEnvironment.getApplication()).prefs.getString("continue_hidden_p", null))
    }

    @Test fun afterHoldThenBackTheFirstOkOnTheCardPlaysIt() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(BACK)
        rule.waitUntil(5_000) { focused() == "Alpha" }
        assertEquals(true, home)
        press(OK)
        assertEquals(false, home)
    }

    @Test fun releasingAHeldOkOpensTheMenuWithoutPressingRemove() {
        openReturning()
        press(DOWN)
        assertEquals("Alpha", focused())
        rule.onRoot().performKeyInput { keyDown(Key(OK)); advanceEventTime(1000); keyUp(Key(OK)) }
        rule.waitForIdle()
        rule.waitUntil(5_000) { focusedIsRemove() }
        assertEquals(false, Settings(RuntimeEnvironment.getApplication()).prefs.contains("continue_hidden_p"))
    }

    @Test fun theUndoKeysReleaseDoesNotPlayTheCardEvenWithTheToastGone() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(OK)
        rule.waitUntil(5_000) { focused() == "Beta" }
        rule.onRoot().performKeyInput { keyDown(Key(OK)); advanceEventTime(6_000); keyUp(Key(OK)) }
        rule.waitForIdle()
        assertEquals(true, home)
        rule.waitUntil(5_000) { focused() == "Alpha" }
    }

    @Test fun openInTheMenuGoesToTheTitlePage() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(DOWN, OK)
        assertEquals("show:a", opened)
    }

    @Test fun aRemovedShowComesBackWhenItIsPlayedAgain() {
        openRemoveMenu(DOWN, card = "Alpha")
        press(OK)
        rule.waitUntil(5_000) { focused() == "Beta" }
        showsBody = """{"shows":[${show("a", "Alpha", "anime", episode("a1", 300.0, 900))},${show("b", "Beta", "anime", episode("b1", 500.0, 100))}]}"""
        home = false
        rule.waitForIdle()
        home = true
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Alpha").fetchSemanticsNodes().isNotEmpty() }
    }

    private var opened: String? = null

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

    private companion object {
        const val RESUME = "▶  RESUME"
        val RAIL_LABELS = setOf("Home", "Library", "Review", "Stats", "Pedro", "Settings")
        val DOWN = Key.DirectionDown.keyCode; val UP = Key.DirectionUp.keyCode; val RIGHT = Key.DirectionRight.keyCode
        val BACK = Key.Back.keyCode; val OK = Key.DirectionCenter.keyCode

        fun mine(id: String, name: String, status: String, progress: Int, episodes: Int, average: Int = 0, next: Int = 0, nextAt: Long = 0) = JSONObject()
            .put("id", id.toInt()).put("kitsu", id).put("native", name).put("romaji", name).put("cover", "/c/$id.jpg").put("banner", "")
            .put("format", "TV").put("episodes", episodes).put("status", status).put("progress", progress).put("score", 0.0)
            .put("average", average).put("genres", JSONArray(listOf("Adventure"))).put("year", 2023).put("next", next).put("nextAt", nextAt)

        fun episode(id: String, resume: Double?, at: Long) =
            """{"id":"$id","title":"Episode 1","season":1,"episode":1,"duration":1400,"thumb":"/t/$id.jpg","scenes":10,
               "seen":2,"easy":80,"resume":${resume ?: "null"},"resumed_at":$at,"watched":false}"""

        fun show(id: String, title: String, kind: String, vararg episodes: String) =
            """{"id":"$id","title":"$title","kind":"$kind","poster":"/p/$id.jpg","lang":"ja","episodes":[${episodes.joinToString(",")}]}"""

        val SHOWS = """{"shows":[${listOf(
            show("a", "Alpha", "anime", episode("a1", 300.0, 200)),
            show("b", "Beta", "anime", episode("b1", 500.0, 100)),
            show("c", "Gamma", "shows", episode("c1", null, 0)),
        ).joinToString(",")}]}"""
    }
}
