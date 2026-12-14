package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun ComposeContentTestRule.focusedTitle(): String? = onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
    c.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: c.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeContentTestRule.press(k: Key) { onRoot().performKeyInput { pressKey(k) }; waitForIdle() }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvOnboardingTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theDictionariesEntryOpensTheQrAndLeavesBackToTheStep() {
        lateinit var activity: androidx.activity.ComponentActivity
        var backs = 0
        rule.setContent {
            activity = LocalContext.current as androidx.activity.ComponentActivity
            androidx.compose.foundation.layout.Column {
                SetDictionaries(Settings(LocalContext.current))
                Button(onClick = {}) { androidx.tv.material3.Text("Start watching") }
            }
            androidx.activity.compose.BackHandler { backs++ }
        }
        rule.onNodeWithText("JAPANESE DICTIONARIES").assertExists()
        rule.onNodeWithText("Free on this TV:", substring = true).assertExists()
        rule.onNodeWithText("Start watching").requestFocus()
        rule.press(Key.DirectionUp)
        assertEquals("Add a dictionary", rule.focusedTitle())
        rule.press(Key.DirectionCenter)
        rule.onNodeWithText("Hide the QR code").assertExists()
        rule.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals("Back from the entry is the step's Back", 1, backs)
    }

    @Test fun settingsHaveTheDictionariesEntryUnderTheFont() {
        SettingsFocus.returning = true
        SettingsFocus.group = SettingsCat.WORDS.ordinal
        rule.setContent { SettingsScreen(Settings(LocalContext.current), testApi(Settings(LocalContext.current)), NO_NAV, onUpdate = {}) }
        rule.onNodeWithText("JAPANESE DICTIONARIES").assertExists()
        rule.onNodeWithText("Free on this TV:", substring = true).assertExists()
        rule.onNodeWithText("Word colouring").requestFocus()
        rule.press(Key.DirectionDown)
        assertEquals("Add a dictionary", rule.focusedTitle())
        rule.press(Key.DirectionCenter)
        rule.onNodeWithText("Hide the QR code").assertExists()
    }

    @Test fun aFailedDictionaryDownloadSaysSo() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        TvMining.fetching = null
        TvMining.unsupported = null
        TvMining.failed = "no internet" to System.currentTimeMillis()
        val said = dictionariesState(context, Settings(context))
        TvMining.failed = null
        assertEquals("Couldn't download them (no internet). Trying again…", said)
    }

    @Test fun everyDownloadFailingShowsTheErrorsAndRetries() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val settings = Settings(context)
        TvMining.languages(context, settings)
        TvMining.unsupported = null
        TvMining.fetching = null
        TvMining.failed = null
        val realInstaller = TvMining.installer
        TvMining.installer = { _, _ -> listOf("jmdict.zip: no internet", "jpdb.zip: no internet") }
        try {
            TvMining.fetchJapanese(context, settings)
            val end = System.currentTimeMillis() + 5_000
            while ((TvMining.fetching != null || TvMining.failed == null) && System.currentTimeMillis() < end) Thread.sleep(20)
            val said = dictionariesState(context, settings)
            assertEquals("Couldn't download them (jmdict.zip: no internet; jpdb.zip: no internet). Trying again…", said)
        } finally {
            TvMining.installer = realInstaller
            TvMining.failed = null
            TvMining.fetching = null
        }
    }

    @Test fun aMissingNativeLibrarySaysSoInsteadOfStarting() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        TvMining.unsupported = "dlopen failed: library not found"
        val said = dictionariesState(context, Settings(context))
        TvMining.unsupported = null
        assertEquals("Dictionaries can't run on this device: dlopen failed: library not found", said)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvReviewTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = org.junit.rules.TemporaryFolder()

    @Test fun showAndTheRatingsAreOnScreenAndRate() {
        val picture = tmp.newFile("frame.png")
        picture.outputStream().use { android.graphics.Bitmap.createBitmap(1280, 720, android.graphics.Bitmap.Config.ARGB_8888)
            .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val card = io.github.pedrubik2000.kumapie.data.SrsCard("師匠", "フランメ「師匠」", "", "ししょう · master ".repeat(120), "new", "", 1,
            android.net.Uri.fromFile(picture).toString())
        val rated = mutableListOf<Int>()
        rule.setContent { ReviewScreen(io.github.pedrubik2000.kumapie.lang.ReviewSource({ listOf(card) }, { _, r -> rated += r }), testApi(Settings(LocalContext.current)), NO_NAV, "ja") }
        rule.waitUntil(5_000) { rule.focusedTitle() == "Show" }
        rule.onNodeWithText("Show").assertIsDisplayed()
        rule.press(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Good").fetchSemanticsNodes().isNotEmpty() }
        listOf("Again", "Hard", "Good", "Easy").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.press(Key.DirectionCenter)
        rule.waitForIdle()
        assertEquals(emptyList<Int>(), rated)
        rule.press(Key.DirectionRight)
        rule.waitUntil(5_000) { rated == listOf(3) }
    }

    @Test fun aCardWithoutAudioOrPictureIsShownAsTextAndRates() {
        val card = io.github.pedrubik2000.kumapie.data.SrsCard("師匠", "フランメ「師匠」", "", "master", "review", "", 2, "", "ししょう")
        val rated = mutableListOf<Int>()
        rule.setContent { ReviewScreen(io.github.pedrubik2000.kumapie.lang.ReviewSource({ listOf(card) }, { _, r -> rated += r }), testApi(Settings(LocalContext.current)), NO_NAV, "ja") }
        rule.waitUntil(5_000) { rule.focusedTitle() == "Show" }
        rule.press(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Good").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, rule.onAllNodesWithText("Listen").fetchSemanticsNodes().size)
        rule.press(Key.DirectionCenter)
        rule.press(Key.DirectionRight)
        rule.waitUntil(5_000) { rated == listOf(3) }
    }

    private fun lastFocused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    @OptIn(ExperimentalTestApi::class)
    private fun pressDialog(k: Key) { rule.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    @Test fun deleteAsksFirstAndCancelIsTheDefault() {
        val card = io.github.pedrubik2000.kumapie.data.SrsCard("師匠", "フランメ「師匠」", "", "master", "review", "", 2, "", "ししょう")
        val gone = mutableListOf<Long>()
        rule.setContent { ReviewScreen(io.github.pedrubik2000.kumapie.lang.ReviewSource({ listOf(card) }, { _, _ -> }, delete = { gone += it.id }), testApi(Settings(LocalContext.current)), NO_NAV, "ja") }
        rule.waitUntil(5_000) { rule.focusedTitle() == "Show" }
        rule.press(Key.DirectionDown)
        rule.waitUntil(5_000) { rule.focusedTitle() == "Delete card" }
        rule.press(Key.DirectionCenter)
        rule.waitUntil(5_000) { lastFocused() == "Cancel" }
        rule.onNodeWithText("Delete this card?").assertIsDisplayed()
        pressDialog(Key.DirectionCenter)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Delete this card?").fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList<Long>(), gone)
        rule.press(Key.DirectionCenter)
        rule.waitUntil(5_000) { lastFocused() == "Cancel" }
        pressDialog(Key.DirectionLeft)
        rule.waitUntil(5_000) { lastFocused() == "Delete" }
        pressDialog(Key.DirectionCenter)
        rule.waitUntil(5_000) { gone == listOf(2L) }
    }
}
