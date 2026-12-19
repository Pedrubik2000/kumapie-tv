package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AudioSources
import io.github.pedrubik2000.kumapie.lang.DictProfiles
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.lang.activeProfile
import io.github.pedrubik2000.kumapie.lang.deleteProfile
import io.github.pedrubik2000.kumapie.lang.newProfile
import org.junit.After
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
class SettingsDictsTest {
    @get:Rule val rule = createComposeRule()

    private val settings get() = Settings(RuntimeEnvironment.getApplication())
    private val yomitan get() = YomitanDictionaries.get(RuntimeEnvironment.getApplication())
    private val folders = listOf("t_alpha", "t_beta", "t_gamma")
    private var addedProfile: String? = null

    @Before fun install() {
        SettingsFocus.returning = false
        settings.prefs.edit().remove("dict_order").apply()
        yomitan.base.mkdirs()
        folders.forEach { f ->
            File(yomitan.base, f).mkdirs()
            yomitan.addCopied(YomitanDictionaries.Dict(f, f.removePrefix("t_").replaceFirstChar(Char::uppercase), "ja", "1", 1, 0, 0, 0))
        }
    }

    @After fun clean() {
        addedProfile?.let { yomitan.deleteProfile(it) }
        folders.forEach { f -> yomitan.all.value.firstOrNull { it.folder == f }?.let { yomitan.delete(f) } }
        settings.prefs.edit().remove("dict_order").remove(AudioSources.KEY).remove("popup_width").remove("popup_height").apply()
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()?.config
        ?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun press(k: Key) { rule.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun open() {
        SettingsFocus.returning = true
        SettingsFocus.group = SettingsCat.LOOKUP.ordinal
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onUpdate = {}) }
        rule.waitForIdle()
    }

    private fun titles(stored: List<String>, items: List<Pair<String, String>>) = DictOrder.sorted(items, stored, { it.first }, { it.second }).map { it.second }

    private val items = listOf("f1" to "Other A", "f2" to "Jitendex", "f3" to "Daijirin es-jp", "f4" to "Other B")

    @Test fun nothingStoredKeepsTodaysOrder() {
        assertEquals(listOf("Daijirin es-jp", "Jitendex", "Other A", "Other B"), titles(emptyList(), items))
    }

    @Test fun aMovedDictionaryComesFirstAndNewOnesFollowByRank() {
        assertEquals(listOf("Other B", "Other A", "Daijirin es-jp", "Jitendex"), titles(listOf("f4", "f1"), items))
        assertEquals(listOf("Jitendex", "Daijirin es-jp", "Other A", "Other B"), titles(listOf("f2"), items))
    }

    @Test fun switchingProfilesRestoresEnabledDictionaries() {
        yomitan.newProfile("Anime")
        addedProfile = yomitan.activeProfile()
        open()
        assertEquals("Profile", focused())
        press(Key.DirectionCenter)
        assertEquals(DictProfiles.MAIN, yomitan.activeProfile())
        press(Key.DirectionDown)
        assertEquals("Alpha", focused())
        press(Key.DirectionCenter)
        press(Key.DirectionCenter)
        assertEquals(false, yomitan.all.value.first().enabled)
        press(Key.Back)
        assertEquals("Alpha", focused())
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        assertEquals(true, yomitan.all.value.first().enabled)
    }

    @Test fun popupAndAudioUseTheRemote() {
        open()
        rule.onNodeWithText("Add a dictionary").requestFocus()
        press(Key.DirectionDown)
        assertEquals("Max width", focused())
        press(Key.DirectionCenter)
        assertEquals(470, settings.popupWidth)
        press(Key.DirectionDown)
        assertEquals("Height", focused())
        press(Key.DirectionCenter)
        assertEquals(300, settings.popupHeight)
        press(Key.DirectionDown)
        assertEquals("Word audio pack on this device", focused())
        press(Key.DirectionCenter)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        press(Key.Back)
        val sources = AudioSources.rows(settings.prefs.getString(AudioSources.KEY, null))
        assertEquals(AudioSources.PACK to false, sources[1])
        assertEquals("Word audio pack on this device", focused())
        press(Key.DirectionUp)
        assertEquals("The PC at home", focused())
        repeat(3) { press(Key.DirectionDown) }
        assertEquals("Phone voice (VOICEVOX or Android)", focused())
    }

    @Test fun okOpensTheMenuMoveDownReordersAndBackReturnsToTheRow() {
        open()
        rule.onNodeWithText("Alpha").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Move down").assertExists()
        assertEquals("Alpha", focused())
        press(Key.DirectionDown)
        assertEquals("Move down", focused())
        press(Key.DirectionCenter)
        assertEquals(listOf("t_beta", "t_alpha", "t_gamma"), yomitan.all.value.map { it.folder }.filter { it in folders })
        assertEquals("Move down", focused())
        rule.onNodeWithText("Move up").assertExists()
        press(Key.Back)
        assertEquals("Alpha", focused())
    }

    @Test fun removeAsksFirstCancelKeepsAndYesRemoves() {
        open()
        rule.onNodeWithText("Beta").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Remove").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Remove Beta?").assertExists()
        assertEquals("Cancel", focused())
        press(Key.DirectionCenter)
        assertEquals(3, yomitan.all.value.count { it.folder in folders })
        rule.onNodeWithText("Remove").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Yes, remove").requestFocus()
        press(Key.DirectionCenter)
        rule.waitUntil(5_000) { yomitan.all.value.count { it.folder in folders } == 2 }
        rule.waitForIdle()
        assertTrue(yomitan.all.value.none { it.folder == "t_beta" })
        assertEquals("Gamma", focused())
    }
}
