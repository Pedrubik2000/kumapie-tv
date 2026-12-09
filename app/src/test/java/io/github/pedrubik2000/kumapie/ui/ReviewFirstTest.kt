package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class ReviewFirstTest {
    @get:Rule val rule = createComposeRule()

    private val episode = Episode("kitsu:1:3", "Episode 3", 1, 3, 1400.0, "", 0, 0, 0, null)
    private val show = Show("kitsu:1", "Baby Step", "stream", "", listOf(episode), "ja")
    private val played = mutableListOf<String>()

    private val due = androidx.compose.runtime.mutableStateOf<ReviewFirst?>(null)

    private fun hero(first_: ReviewFirst?) {
        due.value = first_
        val first = FocusRequester()
        val focus = HomeFocus(ResumeTarget(show, episode, null))
        val api = Addons(emptyList(), RuntimeEnvironment.getApplication().getSharedPreferences("hero", 0))
        rule.setContent {
            CompositionLocalProvider(LocalReviewFirst provides due.value) {
                HomeHero(focus, "" to "", emptySet(), api, first, FocusRequester(), false, true, { _, _ -> played += "play" }, { }, { })
            }
            LaunchedEffect(Unit) { first.focusSoon() }
        }
        rule.waitForIdle()
    }

    @Test fun dueCardsPutReviewThenPlayFirstAndFocused() {
        hero(ReviewFirst(18) { _, _ -> played += "review" })
        rule.onNodeWithText("REVIEW 18, THEN PLAY  ▶").assertIsFocused()
        rule.onNodeWithText("PLAY NOW").assertExists()
        rule.onNodeWithText("EPISODES").assertExists()
        rule.onNodeWithText("18 cards due", substring = true).assertExists()
        rule.onNodeWithText("~6 min first", substring = true).assertExists()
    }

    @Test fun noDueCardsKeepTheHeroAsToday() {
        hero(null)
        rule.onNodeWithText("▶  RESUME").assertIsFocused()
        rule.onNodeWithText("EPISODES").assertExists()
        assertTrue(rule.onAllNodesWithTextCount("PLAY NOW") == 0)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(t: String) =
        onAllNodesWithText(t).fetchSemanticsNodes().size

    @Test fun estimateIsTwentySecondsACardRoundedUp() {
        assertEquals(6, minutesFirst(18))
        assertEquals(1, minutesFirst(1))
        assertEquals(1, minutesFirst(0))
    }

    @Test fun countdownTicksThreeTwoOneThenReturnsSoTheEpisodeStarts() {
        val ticks = mutableListOf<Int>()
        var started = false
        runBlocking { runCountdown(3, { ticks += it }, { }); started = true }
        assertEquals(listOf(3, 2, 1), ticks)
        assertTrue(started)
    }

    @Test fun cancelledCountdownNeverStartsTheEpisode() {
        var started = false
        runCatching { runBlocking { runCountdown(3, { }, { throw kotlinx.coroutines.CancellationException("back") }); started = true } }
        assertFalse(started)
    }

    @Test fun theFirstButtonKeepsItsFocusWhenTheDueCountArrivesLate() {
        hero(null)
        rule.onNodeWithText("▶  RESUME").assertIsFocused()
        due.value = ReviewFirst(18) { _, _ -> played += "review" }
        rule.waitForIdle()
        rule.onNodeWithText("REVIEW 18, THEN PLAY  ▶").assertIsFocused()
        due.value = null
        rule.waitForIdle()
        rule.onNodeWithText("▶  RESUME").assertIsFocused()
    }

    @Test fun theEpisodeOnlyStartsWhileResumed() {
        val owner = object : androidx.lifecycle.LifecycleOwner { val registry = androidx.lifecycle.LifecycleRegistry.createUnsafe(this); override val lifecycle get() = registry }
        var started = 0
        owner.registry.currentState = androidx.lifecycle.Lifecycle.State.CREATED
        startIfResumed(owner.lifecycle) { started++ }
        assertEquals(0, started)
        owner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        startIfResumed(owner.lifecycle) { started++ }
        assertEquals(1, started)
    }
}
