package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeWideTest : TvHomeFixture() {
    private fun settledLeft(): Float { rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle(); return focusedLeft() }

    private fun focusedLeft() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot.left

    @Test fun backFromACardLeavesItsRowScrolledWhereItWas() {
        showsBody = """{"shows":[${listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon").mapIndexed { i, n -> show("s$i", n, "anime", episode("e$i", 300.0, 500L - i)) }.joinToString(",")}]}"""
        openReturning()
        press(DOWN, RIGHT, RIGHT)
        assertEquals("Gamma", focused())
        val left = settledLeft()
        openAndComeBack(card = "Gamma")
        assertEquals(left, settledLeft(), 2f)
        press(RIGHT, RIGHT)
        assertEquals("Epsilon", focused())
        val scrolled = settledLeft()
        openAndComeBack(card = "Epsilon")
        assertEquals(scrolled, settledLeft(), 2f)
    }

    @Test fun chooseFewestToCatchUpThenEnterTheSortedRow() {
        logIn(mine("1", "Kappa", "CURRENT", 1, 12), mine("2", "Lambda", "CURRENT", 10, 12))
        openReturning()
        press(DOWN)
        waitForCard("Kappa")
        press(DOWN)
        assertEquals("MOST RECENT", focused())
        press(RIGHT, OK)
        assertEquals("FEWEST TO CATCH UP", focused())
        openAndComeBack(DOWN, card = "Lambda")
        rule.onNodeWithText("2 left").assertExists()
        press(UP)
        assertEquals("FEWEST TO CATCH UP", focused())
    }

    @Test fun downAfterTwoRightsLandsOnTheCardStraightBelow() {
        showsBody = """{"shows":[${listOf("Alpha", "Beta", "Delta", "Epsilon", "Gamma").mapIndexed { i, n -> show("s$i", n, "anime", episode("e$i", 300.0, 500L - i)) }.joinToString(",")}]}"""
        logIn(mine("1", "Kappa", "CURRENT", progress = 0, episodes = 12), mine("2", "Lambda", "CURRENT", progress = 0, episodes = 12),
            mine("3", "Mu", "CURRENT", progress = 0, episodes = 12), mine("4", "Nu", "CURRENT", progress = 0, episodes = 12))
        openReturning()
        press(DOWN, RIGHT, RIGHT)
        val above = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot
        press(DOWN, DOWN)
        val below = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot
        assertEquals("Kappa", focused())
        assertEquals(above.left, below.left, 2f)
    }

    private fun fiveShows() {
        showsBody = """{"shows":[${listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon").mapIndexed { i, n -> show("s$i", n, "anime", episode("e$i", 300.0, 500L - i)) }.joinToString(",")}]}"""
    }

    private fun focusedTop() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot.top

    @Test fun theFocusedCardSitsAtTheRowsStartAfterTwoRights() {
        fiveShows()
        openReturning()
        press(DOWN, RIGHT, RIGHT)
        assertEquals("Gamma", focused())
        assertEquals(rule.density.run { (RAIL + SLOT_PIN).toPx() }, settledLeft(), 2f)
    }

    @Test fun rightMovesTheRowAtOnceWithoutAGlide() {
        fiveShows()
        openReturning()
        press(DOWN, RIGHT)
        rule.mainClock.autoAdvance = false
        rule.onRoot().performKeyInput { pressKey(Key(RIGHT)) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("Gamma", focused())
        assertEquals(rule.density.run { (RAIL + SLOT_PIN).toPx() }, focusedLeft(), 2f)
        rule.mainClock.autoAdvance = true
    }

    @Test fun rightOnTheLastCardOfALongRowFocusesTheFirstAndLeftOnTheFirstGoesToTheRail() {
        fiveShows()
        openReturning()
        press(DOWN, RIGHT, RIGHT, RIGHT, RIGHT)
        assertEquals("Epsilon", focused())
        val top = focusedTop()
        press(RIGHT)
        assertEquals("Alpha", focused())
        assertEquals(top, focusedTop(), 2f)
        press(Key.DirectionLeft.keyCode)
        assertEquals("Home", focused())
    }

    @Test fun rightOnTheLastCardOfAShortRowStays() {
        openReturning()
        press(DOWN, RIGHT)
        assertEquals("Beta", focused())
        press(RIGHT)
        assertEquals("Beta", focused())
    }

    @Test fun downFromResumeShowsThatTitleInTheHeroWithoutButtons() {
        openHome()
        press(DOWN)
        rule.onNodeWithText("▶  RESUME").assertDoesNotExist()
        rule.onNodeWithText("EPISODES").assertDoesNotExist()
        assertEquals(1, rule.onAllNodesWithText("CONTINUE WATCHING").fetchSemanticsNodes().size)
        press(RIGHT)
        assertEquals("Beta", focused())
    }

    @Test fun upFromTheFirstRowReturnsToResumeAndTheButtonsComeBack() {
        openHome()
        press(DOWN, RIGHT, UP)
        assertEquals(RESUME, focused())
        rule.onNodeWithText("EPISODES").assertExists()
        press(DOWN)
        assertEquals(1, rule.onAllNodesWithText("CONTINUE WATCHING").fetchSemanticsNodes().size)
        press(UP)
        assertEquals(RESUME, focused())
        rule.onNodeWithText("▶  RESUME").assertExists()
    }

    @Test fun downAgainLandsInWatchingOnAniListWithItsFacts() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        press(DOWN)
        waitForCard("Frieren")
        press(DOWN, DOWN)
        assertEquals("Frieren", focused())
        assertEquals(1, rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().size)
        rule.onNodeWithText("28 episodes", substring = true).assertExists()
        rule.onNodeWithText("▶  RESUME").assertDoesNotExist()
        press(DOWN, DOWN)
        assertEquals("Dandadan", focused())
        assertEquals(1, rule.onAllNodesWithText("PLANNING ON ANILIST").fetchSemanticsNodes().size)
    }

    @Test fun homePostersShowNoPercentAndTheHeroShowsTheFocusedOnesDifficulty() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "CURRENT", progress = 3, episodes = 12))
        openHome(queueWith("1" to TitleDifficulty(2.7, 9, null, null)))
        press(DOWN)
        waitForCard("Frieren")
        press(DOWN, DOWN)
        assertEquals("Frieren", focused())
        val tags = rule.onAllNodes(SemanticsMatcher("a percent tag") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { Regex("""\d+%""").matches(it.text) } == true
        }).fetchSemanticsNodes()
        assertEquals(0, tags.size)
        rule.onAllNodesWithText("54%", substring = true).fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test fun theFocusedRowsHeadingSitsBelowTheHero() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        press(DOWN)
        waitForCard("Frieren")
        press(DOWN, DOWN)
        rule.waitForIdle()
        val heroBottom = rule.density.run { rowsTop(false).toPx() }
        rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
        press(DOWN, DOWN)
        rule.waitForIdle()
        rule.onAllNodesWithText("PLANNING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
    }

    @Test fun theLoginLineSitsBelowTheHeroWhenFocused() {
        openHome()
        press(DOWN, DOWN)
        rule.waitForIdle()
        assertEquals("LOG IN", focused())
        rule.onNodeWithText("Log in with AniList to see your lists here").fetchSemanticsNode().boundsInRoot.let { assert(it.top >= rule.density.run { rowsTop(false).toPx() }) { "line at ${it.top}" } }
    }

    @Test fun downFromTheHeroReturnsToTheCardLeftInTheRowNotItsFirstCard() {
        openHome()
        press(DOWN)
        press(RIGHT)
        assertEquals("Beta", focused())
        press(UP)
        rule.waitUntil(5_000) { focused() != "Beta" }
        press(DOWN)
        assertEquals("Beta", focused())
    }
}
