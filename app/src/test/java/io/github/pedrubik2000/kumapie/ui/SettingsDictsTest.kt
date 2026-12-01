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
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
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
        folders.forEach { f -> yomitan.all.value.firstOrNull { it.folder == f }?.let { yomitan.delete(f) } }
        settings.prefs.edit().remove("dict_order").apply()
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()?.config
        ?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun press(k: Key) { rule.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun open() {
        SettingsFocus.returning = true
        SettingsFocus.group = SettingsCat.WORDS.ordinal
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onSaved = {}, onUpdate = {}) }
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

    @Test fun movedAndRemovedShapeTheStoredList() {
        assertEquals(listOf("b", "a", "c"), DictOrder.moved(listOf("a", "b", "c"), 1, -1))
        DictOrder.write(settings.prefs, listOf("a", "b"))
        DictOrder.write(settings.prefs, DictOrder.read(settings.prefs) - "a")
        assertEquals(listOf("b"), DictOrder.read(settings.prefs))
    }

    @Test fun okOpensTheMenuMoveDownReordersAndBackReturnsToTheRow() {
        open()
        rule.onNodeWithText("Alpha").requestFocus()
        press(Key.DirectionCenter)
        rule.onNodeWithText("Move down").assertExists()
        assertEquals("Move down", focused())
        press(Key.DirectionCenter)
        assertEquals(listOf("t_beta", "t_alpha", "t_gamma"), DictOrder.read(settings.prefs))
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
        assertTrue("t_beta" !in DictOrder.read(settings.prefs))
        assertEquals("Gamma", focused())
    }
}
