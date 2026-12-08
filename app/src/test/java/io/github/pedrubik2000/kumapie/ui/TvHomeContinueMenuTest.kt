package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import io.github.pedrubik2000.kumapie.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeContinueMenuTest : TvHomeFixture() {
    private fun holdOk() {
        rule.onRoot().performKeyInput { keyDown(Key(OK)); advanceEventTime(1000); keyUp(Key(OK)) }
        rule.waitForIdle()
    }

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
        rule.onAllNodesWithContentDescription("Beta").fetchSemanticsNodes().let { assertEquals(2, it.size) }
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
        rule.onAllNodesWithContentDescription("Alpha").fetchSemanticsNodes().let { assertEquals(1, it.size) }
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
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals("Alpha", focused())
        rule.onAllNodesWithText("Alpha removed from Continue watching").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        assertEquals(2, rule.onAllNodesWithContentDescription("Beta").fetchSemanticsNodes().size)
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
}
