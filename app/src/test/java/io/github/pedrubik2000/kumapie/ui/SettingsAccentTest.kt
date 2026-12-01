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
class SettingsAccentTest {
    @get:Rule val rule = createComposeRule()
    private val savedAccent = Colors.accent

    @org.junit.After fun restore() { Settings(RuntimeEnvironment.getApplication()).accent = "orange"; Colors.accent = savedAccent }

    @org.junit.Before fun reset() { SettingsFocus.returning = false; SettingsFocus.reopen = false; SettingsFocus.group = SettingsCat.LANGUAGE.ordinal }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config
        ?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    @Test fun rightChangesTheAccentAndTheRowKeepsFocus() {
        SettingsFocus.returning = true
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onSaved = {}, onUpdate = {}) }
        rule.waitForIdle()
        rule.onNodeWithText("Accent colour").requestFocus()
        rule.waitForIdle()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        assertEquals("paper", Settings(RuntimeEnvironment.getApplication()).accent)
        assertEquals(accentPreset("paper").color, Colors.accent)
        assertEquals("Accent colour", focused())
    }
}
