package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class SettingsConfirmTest {
    @get:Rule val rule = createComposeRule()
    @org.junit.Before fun resetFocusMemory() { SettingsFocus.returning = false; SettingsFocus.reopen = false }

    private val settings get() = Settings(RuntimeEnvironment.getApplication())

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config
        ?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun press(k: Key) { rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun openOnRemoveKey() {
        settings.jimakuKey = "abc123"
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onSaved = {}, onUpdate = {}) }
        rule.waitUntil(5_000) { focused() == "Watching" }
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        rule.onNodeWithText("Forget the Jimaku key").requestFocus()
        rule.waitForIdle()
    }

    @Test fun removeKeyAsksFirstAndActsOnTheSecondOk() {
        openOnRemoveKey()
        press(Key.DirectionCenter)
        assertEquals("abc123", settings.jimakuKey)
        rule.onNodeWithText("Remove the Jimaku key?").assertExists()
        rule.onNodeWithText("Yes, remove").assertExists()
        press(Key.DirectionCenter)
        assertEquals("", settings.jimakuKey)
    }

    @Test fun leavingTheRowTakesTheQuestionBack() {
        openOnRemoveKey()
        press(Key.DirectionCenter)
        press(Key.DirectionUp)
        rule.onNodeWithText("Yes, remove").assertDoesNotExist()
        rule.onNodeWithText("Remove key").assertExists()
        assertEquals("abc123", settings.jimakuKey)
    }

    @Test fun aMenuLanguageRestartKeepsTheWayBackToSettings() {
        SettingsFocus.reopen = true
        SettingsFocus.returning = true
        rule.setContent { io.github.pedrubik2000.kumapie.App(Settings(LocalContext.current)) }
        rule.waitForIdle()
        assertEquals(false, SettingsFocus.reopen)
        assertEquals(true, SettingsFocus.returning)
    }
}
