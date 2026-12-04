package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.DiscoverMode
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.PickStore
import io.github.pedrubik2000.kumapie.ui.candidates
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DiscoverModesTest {
    @get:Rule val rule = createComposeRule()

    private fun mine(id: Int, name: String) = Mine(id, "$id", name, "$name romaji", "", "", "TV", 12, "PLANNING", 0, 0.0, 70, listOf("Drama"), 2020)

    private val settings get() = Settings(RuntimeEnvironment.getApplication())

    @Test fun theModeIsRememberedAndTheFirstOneDependsOnTheLogin() {
        assertEquals(DiscoverMode.BROWSE, settings.discoverMode())
        settings.prefs.edit().putString("anilist_token", "t").commit()
        assertEquals(DiscoverMode.PICK, settings.discoverMode())
        settings.saveDiscoverMode(DiscoverMode.DUEL)
        assertEquals(DiscoverMode.DUEL, settings.discoverMode())
    }

    @Test fun tappingASegmentSwitchesTheMode() {
        rule.setContent {
            var mode by remember { mutableStateOf(DiscoverMode.PICK) }
            DiscoverSegments(mode, { mode = it })
            io.github.pedrubik2000.kumapie.mobile.ui.CapsLabel(mode.name)
        }
        rule.onNodeWithText("PICK").assertExists()
        rule.onNodeWithText("This or that").performClick()
        rule.onNodeWithText("DUEL").assertExists()
        rule.onNodeWithText("Browse").performClick()
        rule.onNodeWithText("BROWSE").assertExists()
    }

    @Test fun notForMeShowsUndoAndUndoBringsTheTitleBack() {
        val pick = PickState(PickStore(settings.prefs)).also { it.ready = true }
        val all = listOf(mine(1, "Alpha"), mine(2, "Beta"))
        rule.setContent { PickPhone(pick, remember(pick.hidden) { candidates(all, pick.hidden) }, { null }, { "" }, { emptyList() }, {}, {}) }
        rule.onNodeWithText("Alpha").assertExists()
        rule.onNodeWithText("✕ NOT FOR ME").performClick()
        rule.onNodeWithText("Beta").assertExists()
        rule.onNodeWithText("↶ UNDO").performClick()
        rule.onNodeWithText("Alpha").assertExists()
        assertEquals(emptySet<Int>(), pick.hidden)
    }
}
