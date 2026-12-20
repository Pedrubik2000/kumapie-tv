package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeClassicTest : TvHomeFixture() {
    @Before fun classicHome() {
        Settings(RuntimeEnvironment.getApplication()).homeClassic = true
    }

    private fun focusedLeft() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot.left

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

    @Test fun planningTracksASyncedChoiceAndStopsAtBothEnds() {
        logIn(mine("1", "Kappa", "PLANNING", 0, 24), mine("2", "Lambda", "PLANNING", 0, 12))
        openHome()
        press(DOWN, DOWN)
        assertEquals("BEST FOR YOU", focused())
        press(androidx.compose.ui.input.key.Key.DirectionLeft.keyCode)
        assertEquals("BEST FOR YOU", focused())
        val prefs = Settings(RuntimeEnvironment.getApplication()).prefs
        rule.runOnIdle { HomeSort.choose(prefs, false, HomeSort.Sort.SHORTEST) }
        press(RIGHT)
        assertEquals("SHORTEST FIRST", focused())
        press(DOWN)
        assertEquals("Lambda", focused())
        rule.onNodeWithText("12 ep").assertExists()
        press(UP, UP)
        assertEquals("Alpha", focused())
    }

    @Test fun downAgainLandsInWatchingOnAniListWithTheFactChips() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        waitForCard("Frieren")
        press(DOWN, DOWN, DOWN)
        assertEquals("Frieren", focused())
        assertEquals(2, rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().size)
        rule.onNodeWithText("On AniList: Watching").assertExists()
        assert(rule.onAllNodesWithText("Ep 11/28").fetchSemanticsNodes().size >= 2)
        rule.onNodeWithText("AniList 90").assertExists()
        rule.onNodeWithText("▶  RESUME").assertDoesNotExist()
        press(DOWN, DOWN)
        assertEquals("Dandadan", focused())
        rule.onNodeWithText("PLANNING ON ANILIST · NOT STARTED").assertExists()
    }

    @Test fun homePostersShowNoPercentAndTheHeroShowsTheFocusedOnesDifficulty() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28, average = 90), mine("2", "Dandadan", "CURRENT", progress = 3, episodes = 12))
        openHome(queueWith("1" to TitleDifficulty(2.7, 9, null, null)))
        waitForCard("Frieren")
        press(DOWN, DOWN, DOWN)
        val tags = rule.onAllNodes(SemanticsMatcher("a percent tag") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { Regex("""\d+%""").matches(it.text) } == true
        }).fetchSemanticsNodes()
        assertEquals(0, tags.size)
        rule.onAllNodesWithText("54%", substring = true).fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test fun theFocusedRowsHeadingSitsBelowTheHero() {
        logIn(mine("1", "Frieren", "CURRENT", progress = 11, episodes = 28), mine("2", "Dandadan", "PLANNING", progress = 0, episodes = 12))
        openHome()
        waitForCard("Frieren")
        press(DOWN, DOWN, DOWN)
        rule.waitForIdle()
        val heroBottom = 250 * 2f
        rule.onAllNodesWithText("WATCHING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
        press(DOWN, DOWN)
        rule.waitForIdle()
        rule.onAllNodesWithText("PLANNING ON ANILIST").fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot.let { assert(it.top >= heroBottom) { "heading at ${it.top}" } }
    }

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

    @Test fun theLoginLineSitsBelowTheHeroWhenFocused() {
        openHome()
        press(DOWN, DOWN)
        rule.waitForIdle()
        assertEquals("LOG IN", focused())
        rule.onNodeWithText("Log in with AniList to see your lists here").fetchSemanticsNode().boundsInRoot.let { assert(it.top >= 250 * 2f) { "line at ${it.top}" } }
    }

    @Test fun backInTheRowsGoesUpToResume() {
        openHome()
        press(DOWN, DOWN, RIGHT)
        assert(focused() != RESUME)
        press(BACK)
        rule.waitUntil(2_000) { focused() == RESUME }
    }
}
