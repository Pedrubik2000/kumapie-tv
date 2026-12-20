package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.ui.browseLimit
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.ui.AccentPresets
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LIMIT_MAX
import io.github.pedrubik2000.kumapie.ui.library
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BrowseAndAccentTest {
    @get:Rule val rule = createComposeRule()

    private val settings get() = Settings(RuntimeEnvironment.getApplication())

    @Test fun browseKeepsUnratedTitlesAndIncludesTheSelectedBand() {
        val title = Found("kitsu:123", "series", "Test", "", "")
        assertTrue(title.withinLimit(0) { error("Disabled") })
        assertTrue(title.withinLimit(2) { null })
        assertTrue(title.withinLimit(2) { 1 })
        assertFalse(title.withinLimit(2) { assertEquals("123", it); 2 })
        assertTrue(title.copy(id = "tt123").withinLimit(2) { error("No Kitsu ID") })
    }

    @Test fun browseAndLibraryUseIndependentTvPreferences() {
        settings.library = settings.library.copy(inProgress = true, limit = 3)
        settings.browseLimit = 1
        assertTrue(settings.prefs.getBoolean("library_in_progress", false))
        assertEquals(1, settings.prefs.getInt("discover_limit", -1))
        settings.prefs.edit().putInt("discover_limit", 99).apply()
        assertEquals(LIMIT_MAX, settings.browseLimit)
        assertEquals(3, settings.library.limit)
    }

    @Test fun narrowContinueMenuOpensThePicturePicker() {
        val episode = Episode("1", "Episode", 1, 1, 1200.0, "", 0, 0, 0, null)
        val pick = ContinuePick(Show("s", "Title", "stream", "", listOf(episode)), episode)
        var opened = false
        rule.setContent { ContinueMenu(pick, false, {}, {}, {}, onPicture = { opened = true }) }
        rule.onNodeWithText("Change picture").performClick()
        assertTrue(opened)
    }

    @Test fun eachSwatchUpdatesTheLiveAccentAndPersistsItsKey() {
        val previous = Colors.accent
        try {
            rule.setContent { MobileTheme { AccentPicker(settings) } }
            AccentPresets.forEach { preset ->
                rule.onNodeWithText(preset.name).performClick().assertIsSelected()
                assertEquals(preset.key, settings.prefs.getString("accent", null))
                assertEquals(preset.color, Colors.accent)
            }
        } finally {
            Colors.accent = previous
        }
    }
}
