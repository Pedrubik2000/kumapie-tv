package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.JitenApi
import io.github.pedrubik2000.kumapie.lang.JitenHttp
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import io.github.pedrubik2000.kumapie.lang.JitenStore
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvLibraryFocusTest {
    @get:Rule val rule = createComposeRule()

    private var showing by mutableStateOf(true)
    private val opened = ArrayList<Found>()

    @Before fun forget() {
        LibraryMemory.forget()
    }

    private var refresh: ((List<Mine>) -> Unit)? = null
    private var reads = 0
    private var autoFresh = false
    private var savedHere = emptyList<Found>()

    private fun discovery() = object : Discovery {
        override suspend fun board() = emptyList<Pair<String, List<Found>>>()
        override suspend fun discover(q: String) = emptyList<Found>()
        override suspend fun discoverMeta(type: String, id: String) = JSONObject()
        override suspend fun discoverStreams(type: String, id: String) = JSONArray()
        override suspend fun saved() = savedHere
        override suspend fun save(title: Found, on: Boolean) = emptyList<Found>()
        override suspend fun seen(id: String, on: Boolean) = Unit
    }

    private fun mine(id: Int, name: String, status: String, progress: Int = 0, episodes: Int = 12) = JSONObject()
        .put("id", id).put("kitsu", "$id").put("native", name).put("romaji", name).put("cover", "/c/$id.jpg").put("banner", "")
        .put("format", "TV").put("episodes", episodes).put("status", status).put("progress", progress).put("score", 0.0)
        .put("average", 80).put("genres", JSONArray(listOf("Adventure"))).put("year", 2023)

    private val lists = listOf(
        mine(1, "Frieren", "CURRENT", 11, 28), mine(2, "Bocchi", "CURRENT", 3), mine(3, "Dandadan", "PLANNING"),
        mine(4, "Kaiju", "PLANNING", 2), mine(5, "Lupin", "PLANNING"),
    )

    private fun logIn(mine: List<JSONObject> = lists) {
        Settings(RuntimeEnvironment.getApplication()).prefs.edit().putString("anilist_token", "t").putString("anilist_user", "pedro")
            .putString(AniListLists.CACHE + "_pedro", JSONArray(mine).toString()).commit()
        val covers = RuntimeEnvironment.getApplication().getSharedPreferences("backdrops_kitsu", 0).edit()
        mine.forEach { covers.putString("kitsu:" + it.getString("kitsu"), "/b/${it.getString("kitsu")}.jpg") }
        covers.commit()
    }

    private fun queue(vararg values: Pair<String, TitleDifficulty>): JitenQueue {
        val store = JitenStore(File(RuntimeEnvironment.getApplication().cacheDir, "jiten-lib-${System.nanoTime()}.json"))
        values.forEachIndexed { i, (kitsu, d) -> store.linkKitsu(kitsu, 100 + i); store.put(100 + i, d) }
        return JitenQueue(store, JitenApi(JitenHttp), resolve = { null }, idle = { false })
    }

    private fun open(jiten: JitenQueue = queue()) {
        rule.setContent {
            if (showing) LibraryScreen(discovery(), Settings(RuntimeEnvironment.getApplication()), onHome = {}, onDiscover = {}, onReview = {}, onSettings = {},
                onOpen = { opened += it; showing = false }, jiten = jiten, read = { prefs, user, _, _, fresh -> reads++; refresh = fresh; AniListLists.cached(prefs, user).also { if (autoFresh) fresh(it) } })
        }
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.Text)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    }

    private fun focusedCard(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    private fun press(vararg keys: Long) = keys.map(::Key).forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun waitFocus(want: (String?) -> Boolean) = rule.waitUntil(5_000) { want(focused()) }

    private fun hasCard(title: String) = rule.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    private fun selectPlanning() {
        waitFocus { it?.startsWith("Watching") == true }
        press(DOWN, OK)
        rule.waitUntil(5_000) { hasCard("Dandadan") }
    }

    @Test fun opensOnWatchingWithItsTitles() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        rule.waitUntil(5_000) { hasCard("Frieren") }
        assertTrue(hasCard("Bocchi"))
        assertTrue(!hasCard("Dandadan"))
        assertTrue(hasText("Watching · 2 titles"))
    }

    @Test fun opensOnPlanningWhenWatchingIsEmpty() {
        logIn(lists.drop(2))
        open()
        waitFocus { it?.startsWith("Planning") == true }
        rule.waitUntil(5_000) { hasCard("Dandadan") }
    }

    @Test fun downSelectsPlanningAndTheGridChanges() {
        logIn()
        open()
        selectPlanning()
        assertTrue(focused()?.startsWith("Planning") == true)
        assertTrue(!hasCard("Frieren"))
        assertTrue(hasText("Planning · 3 titles"))
    }

    @Test fun movingFocusOverTheListRowsChangesNothingOkSelectsAndRightEntersTheSelectedGrid() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        rule.waitUntil(5_000) { hasCard("Frieren") }
        press(DOWN, DOWN, DOWN, DOWN)
        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(hasCard("Frieren") && !hasCard("Dandadan"))
        press(UP, UP, UP)
        assertTrue(focused()?.startsWith("Planning") == true)
        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(hasCard("Frieren") && !hasCard("Dandadan"))
        press(RIGHT)
        assertEquals("Frieren", focused())
        press(LEFT)
        assertTrue(focused()?.startsWith("Watching") == true)
        press(DOWN, OK)
        rule.waitUntil(5_000) { hasCard("Dandadan") && !hasCard("Frieren") }
    }

    @Test fun rightEntersTheGridAndLeftReturnsToTheSelectedList() {
        logIn()
        open()
        selectPlanning()
        press(RIGHT)
        assertEquals("Dandadan", focused())
        press(RIGHT)
        assertEquals("Kaiju", focused())
        press(LEFT)
        assertEquals("Dandadan", focused())
        press(LEFT)
        assertTrue(focused()?.startsWith("Planning") == true)
        press(RIGHT)
        assertEquals("Dandadan", focused())
    }

    @Test fun leftFromACoverInTheFirstColumnOfTheSecondRowGoesToTheSelectedList() {
        logIn((10..18).map { mine(it, "T$it", "PLANNING") })
        open()
        waitFocus { it?.startsWith("Planning") == true }
        rule.waitUntil(5_000) { hasCard("T10") }
        press(RIGHT, DOWN)
        assertEquals("T16", focused())
        press(LEFT)
        assertTrue(focused()?.startsWith("Planning") == true)
    }

    @Test fun downOnTheLastRowAndRightOnTheLastColumnDoNothing() {
        logIn((10..18).map { mine(it, "T$it", "PLANNING") })
        open()
        waitFocus { it?.startsWith("Planning") == true }
        rule.waitUntil(5_000) { hasCard("T10") }
        press(RIGHT, DOWN)
        assertEquals("T16", focused())
        press(DOWN)
        assertEquals("T16", focused())
        press(RIGHT, RIGHT)
        assertEquals("T18", focused())
        press(RIGHT, DOWN)
        assertEquals("T18", focused())
    }

    @Test fun anEmptyListsRowDoesNotPromiseTheTitlesToTheRight() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        press(DOWN, DOWN, OK)
        rule.waitUntil(5_000) { hasText("Nothing in this list yet. Pick another list on the left.") }
        assertTrue(focused()?.startsWith("Completed") == true)
        assertEquals("OK Select", Hints.line())
    }

    @Test fun theHintLineFollowsTheFocusFromAListRowToACover() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        assertEquals("OK Select · ▶ Titles", Hints.line())
        rule.waitUntil(5_000) { hasCard("Frieren") }
        press(RIGHT)
        assertEquals("OK Open", Hints.line())
        assertTrue(rule.onAllNodesWithTag("hints").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun leftFromTheColumnGoesToTheRailAndRightComesBackToTheSelectedList() {
        logIn()
        open()
        selectPlanning()
        press(LEFT)
        assertEquals("Library", focused())
        press(RIGHT)
        assertTrue(focused()?.startsWith("Planning") == true)
    }

    @Test fun upFromTheTopOfTheGridStaysAndTheSortRowStepsWithLeftAndRight() {
        logIn()
        open()
        selectPlanning()
        press(RIGHT, UP)
        assertEquals("Dandadan", focused())
        press(LEFT)
        rule.onNodeWithText("Sort").requestFocus()
        assertTrue(hasText("‹  My order  ›"))
        press(RIGHT)
        assertTrue(hasText("‹  Easiest first  ›"))
        press(LEFT, LEFT)
        assertTrue(hasText("‹  Year  ›"))
    }

    @Test fun theLibraryColumnScrollsWithFocusToItsLastRow() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        repeat(25) { if (focused()?.startsWith("Show only") != true) press(DOWN) }
        assertTrue(focused()?.startsWith("Show only") == true)
        rule.onNodeWithText("Show only").assertIsDisplayed()
    }

    @Test fun anEmptyTagsPickerSaysSoKeepsTheFocusInsideAndBackClosesItToTheRow() {
        logIn()
        open()
        selectPlanning()
        rule.onNodeWithText("Tags").requestFocus()
        press(OK)
        rule.waitUntil(5_000) { hasText("No tags yet: they arrive with the next AniList refresh") }
        waitFocus { it == "Clear" }
        press(BACK)
        waitFocus { it?.startsWith("Tags") == true }
        assertTrue(hasCard("Dandadan"))
    }

    @Test fun okOnGenresOpensThePickerAndOkCyclesAChipIncludeThenExcludeThenOffAndBackClosesIt() {
        logIn()
        open()
        selectPlanning()
        rule.onNodeWithText("Genres").requestFocus()
        press(OK)
        rule.waitUntil(5_000) { hasText("Filter Planning") }
        waitFocus { it?.startsWith("Adventure") == true }
        press(LEFT)
        assertTrue(focused()?.startsWith("Adventure") == true)
        press(OK)
        rule.waitUntil(5_000) { hasText("Planning · 3 of 3 shown · Adventure") }
        press(OK)
        rule.waitUntil(5_000) { hasText("Planning · 0 of 3 shown · no Adventure") }
        press(OK)
        rule.waitUntil(5_000) { hasText("Planning · 3 titles") }
        press(OK, OK)
        press(BACK)
        waitFocus { it?.startsWith("Genres") == true }
        rule.waitUntil(5_000) { hasText("Nothing here with these filters. Change the filters on the left.") }
    }


    @Test fun backFromTheGridGoesToTheColumn() {
        logIn()
        open()
        selectPlanning()
        press(RIGHT)
        press(BACK)
        assertTrue(focused()?.startsWith("Planning") == true)
    }

    @Test fun rightOnShowOnlyFiltersTheListAndRightAgainClearsIt() {
        logIn()
        open()
        selectPlanning()
        rule.onNodeWithText("Show only").requestFocus()
        press(RIGHT)
        rule.waitUntil(5_000) { hasText("Planning · 1 of 3 shown") }
        assertTrue(hasCard("Kaiju"))
        assertTrue(!hasCard("Dandadan"))
        press(RIGHT)
        rule.waitUntil(5_000) { hasText("Planning · 3 titles") }
    }


    @Test fun leftAndRightOnTheDifficultyRowChangeTheLimitAndDoNotLeaveIt() {
        logIn()
        open(jiten = queue("1" to TitleDifficulty(2.7, 9, null, null)))
        waitFocus { it?.startsWith("Watching") == true }
        rule.onNodeWithText("Difficulty").requestFocus()
        assertTrue(hasText("‹  Any  ›"))
        press(RIGHT)
        assertTrue(hasText("‹  Beginner  ›"))
        rule.waitUntil(5_000) { hasText("Watching · 1 of 2 shown · 1 not rated yet") }
        assertTrue(!hasCard("Frieren"))
        assertTrue(hasCard("Bocchi"))
        press(RIGHT, RIGHT)
        assertTrue(hasText("‹  Average  ›"))
        rule.waitUntil(5_000) { hasText("Watching · 2 of 2 shown · 1 not rated yet") }
        assertTrue(hasCard("Frieren"))
        assertTrue(hasCard("Bocchi"))
        press(LEFT)
        assertTrue(hasText("‹  Easy  ›"))
        assertTrue(focused()?.startsWith("Difficulty") == true)
        press(UP)
        assertTrue(focused()?.startsWith("Sort") == true)
    }

    @Test fun loggedOutShowsTheLoginLineWithFocusOnLogIn() {
        open()
        waitFocus { it == "Log in" }
        assertTrue(hasText("Nothing played yet"))
    }

    @Test fun loggedOutShowsWhatWasPlayedInKumapieWithTheAniListRowLast() {
        savedHere = listOf(Found("kitsu:7", "series", "Frieren", "/c/7.jpg", "2023", nameJa = "葬送のフリーレン"))
        open()
        rule.waitUntil(5_000) { hasText("Log in for your AniList lists") }
        assertTrue(hasText("IN KUMAPIE"))
        assertTrue(hasCard("葬送のフリーレン"))
        assertTrue(!hasText("Genres"))
    }

    @Test fun downAndUpFromTheLoginButtonKeepTheFocusOutOfTheRail() {
        open()
        waitFocus { it == "Log in" }
        press(DOWN)
        assertEquals("Log in", focused())
        press(UP)
        assertEquals("Log in", focused())
    }

    @Test fun leftFromTheLoginButtonLandsOnTheLibraryItemOfTheRail() {
        open()
        waitFocus { it == "Log in" }
        press(LEFT)
        waitFocus { it == "Library" }
    }

    @Test fun anEmptyListSaysSoAndFiltersThatHideEverythingSayThat() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        press(DOWN, DOWN, OK)
        rule.waitUntil(5_000) { hasText("Nothing in this list yet. Pick another list on the left.") }
        press(UP, OK)
        rule.waitUntil(5_000) { hasCard("Dandadan") }
        rule.onNodeWithText("Format").requestFocus()
        press(RIGHT, RIGHT)
        rule.waitUntil(5_000) { hasText("Nothing here with these filters. Change the filters on the left.") }
    }

    @Test fun okOnACoverOpensItAndComingBackFocusesItAgain() {
        logIn()
        open()
        selectPlanning()
        press(RIGHT, RIGHT, OK)
        rule.waitUntil(5_000) { opened.isNotEmpty() }
        assertEquals("kitsu:4", opened.single().id)
        showing = true
        waitFocus { it == "Kaiju" }
        assertTrue(hasText("Planning · 3 titles"))
    }

    private fun entryOf(id: Int, name: String, status: String, progress: Int = 0) =
        Mine(id, "$id", name, name, "/c/$id.jpg", "", "TV", 12, status, progress, 0.0, 80, listOf("Adventure"), 2023)

    private fun fresh(vararg m: Mine) {
        rule.waitUntil(5_000) { refresh != null }
        rule.runOnUiThread { refresh!!(m.toList()) }
    }

    private fun returnTo(list: LibraryList, cover: Int, filters: LibraryFilters) {
        Settings(RuntimeEnvironment.getApplication()).library = filters
        LibraryMemory.list = list
        LibraryMemory.open(cover, "pedro")
    }

    private fun expectFocusOn(name: String) {
        var nothing = false
        rule.waitUntil(5_000) { nothing = nothing || hasText("Nothing here with these filters. Change the filters on the left."); focusedCard() == name }
        assertTrue(!nothing)
    }

    private fun level(raw: Double) = TitleDifficulty(raw, 9, null, null)

    @Test fun returningWithALimitFocusesTheOpenedCoverAndNeverShowsNothingHere() {
        logIn()
        returnTo(LibraryList.PLANNING, 4, LibraryFilters(limit = 3))
        open(jiten = queue("3" to level(0.5), "4" to level(2.5), "5" to level(4.5)))
        expectFocusOn("Kaiju")
    }

    @Test fun returningWithEasiestFirstFocusesTheOpenedCoverByKey() {
        logIn()
        returnTo(LibraryList.PLANNING, 4, LibraryFilters(sort = LibrarySort.EASIEST))
        open(jiten = queue("3" to level(0.5), "4" to level(4.5), "5" to level(2.5)))
        expectFocusOn("Kaiju")
    }


    @Test fun aRefreshThatRemovesTheFocusedCoverWaitsUntilFocusLeavesTheGrid() {
        logIn()
        open()
        selectPlanning()
        press(RIGHT, RIGHT)
        assertEquals("Kaiju", focused())
        fresh(entryOf(1, "Frieren", "CURRENT", 11), entryOf(2, "Bocchi", "CURRENT", 3), entryOf(3, "Dandadan", "PLANNING"), entryOf(5, "Lupin", "PLANNING"))
        rule.waitForIdle()
        assertTrue(hasCard("Kaiju"))
        assertEquals("Kaiju", focused())
        press(LEFT, LEFT)
        rule.waitUntil(5_000) { !hasCard("Kaiju") }
        assertTrue(focused()?.startsWith("Planning") == true)
    }

    @Test fun aRefreshThatEmptiesTheListKeepsFocusOnTheColumnRow() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        rule.waitUntil(5_000) { hasCard("Frieren") }
        fresh(entryOf(3, "Dandadan", "PLANNING"))
        rule.waitUntil(5_000) { hasText("Nothing in this list yet. Pick another list on the left.") }
        assertTrue(focused()?.startsWith("Watching") == true)
    }

    @Test fun rightFromTheColumnAfterScrollingTheGridLandsOnACover() {
        logIn(listOf(mine(1, "Wa", "CURRENT", 1)) + (10..45).map { mine(it, "Cover$it", "PLANNING") })
        open()
        waitFocus { it?.startsWith("Watching") == true }
        press(DOWN, OK)
        rule.waitUntil(5_000) { hasCard("Cover10") }
        press(RIGHT, DOWN, DOWN, DOWN, DOWN)
        assertEquals("Cover34", focused())
        press(LEFT)
        assertTrue(focused()?.startsWith("Planning") == true)
        press(RIGHT)
        assertTrue(focused()?.startsWith("Cover") == true)
    }

    @Test fun theListIsReadOnceInTenMinutesNotOnEveryEntry() {
        autoFresh = true
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        assertEquals(1, reads)
        showing = false
        rule.waitForIdle()
        showing = true
        waitFocus { it?.startsWith("Watching") == true }
        assertEquals(1, reads)
    }

    @Test fun anEmptyCacheOpensOnTheFirstListWithTitlesOnceTheyArrive() {
        logIn(emptyList())
        RuntimeEnvironment.getApplication().getSharedPreferences("backdrops_kitsu", 0).edit().putString("kitsu:3", "/b/3.jpg").commit()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        fresh(entryOf(3, "Dandadan", "PLANNING"))
        rule.waitUntil(5_000) { hasCard("Dandadan") }
    }

    private fun searchFocused() = rule.onAllNodes(isFocused() and androidx.compose.ui.test.hasImeAction(androidx.compose.ui.text.input.ImeAction.Done))
        .fetchSemanticsNodes().isNotEmpty()

    @Test fun rightAndLeftLeaveTheSearchField() {
        logIn()
        open()
        waitFocus { it?.startsWith("Watching") == true }
        rule.waitUntil(5_000) { hasCard("Frieren") }
        val search = rule.onNode(androidx.compose.ui.test.hasImeAction(androidx.compose.ui.text.input.ImeAction.Done))
        search.requestFocus()
        assertTrue(searchFocused())
        press(RIGHT)
        assertEquals("Frieren", focused())
        search.requestFocus()
        assertTrue(searchFocused())
        press(LEFT)
        assertTrue(!searchFocused())
    }

    private companion object {
        val DOWN = Key.DirectionDown.keyCode; val UP = Key.DirectionUp.keyCode; val LEFT = Key.DirectionLeft.keyCode
        val RIGHT = Key.DirectionRight.keyCode; val OK = Key.DirectionCenter.keyCode; val BACK = Key.Back.keyCode
    }
}
