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
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class SettingsCatsTest {
    @get:Rule val rule = createComposeRule()

    private val settings get() = Settings(RuntimeEnvironment.getApplication())

    @Before fun clean() {
        SettingsFocus.returning = false; SettingsFocus.reopen = false; SettingsFocus.group = 0
        settings.server = ""
        settings.prefs.edit().remove("sync_with").putBoolean(DeviceSync.ANSWERS, false).apply()
    }

    @After fun restore() { clean() }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config
        ?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun press(k: Key) { rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun pair() = settings.prefs.edit().putString("sync_with", """{"name":"Tab S7","address":"10.0.0.5:47823","secret":"s"}""").apply()

    @Test fun eightCategoriesWithoutAServerAndVideoSourcesGoesWithOne() {
        assertEquals(listOf("Subtitles", "Words", "Shows", "Video sources", "Remote", "Language and colour", "Sync", "This TV"),
            settingsCats(settings).map { it.title() })
        settings.server = "http://pc:8769"
        assertEquals(listOf("Subtitles", "Words", "Shows", "Remote", "Language and colour", "Sync", "This TV"), settingsCats(settings).map { it.title() })
    }

    @Test fun theSyncPageTitleFollowsTheState() {
        assertEquals("Not syncing", syncTitle(syncState(settings), ""))
        pair()
        assertEquals("Syncing with Tab S7", syncTitle(syncState(settings), DeviceSync.with(settings)?.name.orEmpty()))
        settings.prefs.edit().putBoolean(DeviceSync.ANSWERS, true).apply()
        assertEquals("This TV is the main hub", syncTitle(syncState(settings), ""))
        settings.server = "http://pc:8769"
        assertEquals("Syncing with the main kumapie", syncTitle(syncState(settings), ""))
    }

    @Test fun stopSyncingAsksFirstThenForgetsTheDevice() {
        pair()
        SettingsFocus.returning = true
        SettingsFocus.group = SettingsCat.SYNC.ordinal
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onSaved = {}, onUpdate = {}) }
        rule.waitForIdle()
        rule.onNodeWithText("Syncing with Tab S7").assertExists()
        rule.onNodeWithText("Set up sync again").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Stop syncing").requestFocus()
        rule.waitForIdle()
        press(Key.DirectionCenter)
        assertNotNull(DeviceSync.with(settings))
        rule.onNodeWithText("Stop syncing this device?").assertExists()
        press(Key.DirectionCenter)
        assertNull(DeviceSync.with(settings))
    }

    private fun openIn(cat: SettingsCat) {
        SettingsFocus.returning = true
        SettingsFocus.group = cat.ordinal
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onSaved = {}, onUpdate = {}) }
        rule.waitForIdle()
    }

    private fun openSetup() {
        openIn(SettingsCat.SYNC)
        rule.onNodeWithText("Set up sync", substring = true).requestFocus()
        press(Key.DirectionCenter)
    }

    @Test fun comingBackToAnotherCategoryThanRemoteFocusesItsFirstRow() {
        openIn(SettingsCat.LANGUAGE)
        assertEquals("Menu language", focused())
    }

    @Test fun theHubToggleChangesBothPrefsTogether() {
        openSetup()
        rule.onNodeWithText("Make this TV the main hub").requestFocus()
        press(Key.DirectionCenter)
        assertEquals(true, settings.prefs.getBoolean(DeviceSync.ANSWERS, false))
        assertEquals(true, settings.prefs.getBoolean(DeviceSync.BACKGROUND, false))
        press(Key.DirectionCenter)
        assertEquals(false, settings.prefs.getBoolean(DeviceSync.ANSWERS, true))
        assertEquals(false, settings.prefs.getBoolean(DeviceSync.BACKGROUND, true))
    }

    @Test fun withAServerTheSetupPageHasNoFindPairOrHubRows() {
        settings.server = "http://pc:8769"
        openSetup()
        rule.onNodeWithText("Type its address").assertExists()
        rule.onNodeWithText("Stop syncing").assertExists()
        rule.onNodeWithText("Find devices").assertDoesNotExist()
        rule.onNodeWithText("Pair by address", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Make this TV the main hub").assertDoesNotExist()
        assertEquals("Type its address", focused())
    }

    @Test fun aHubWithAPairedDeviceAlsoShowsSyncNow() {
        pair()
        settings.prefs.edit().putBoolean(DeviceSync.ANSWERS, true).apply()
        openIn(SettingsCat.SYNC)
        rule.onNodeWithText("This TV is the main hub").assertExists()
        rule.onNodeWithText("Sync now").assertExists()
    }
}
