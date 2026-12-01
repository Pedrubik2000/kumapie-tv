package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.Tr
import io.github.pedrubik2000.kumapie.i18n.tr
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class LanguageSwitchTest {
    @get:Rule val rule = createComposeRule()

    @After fun english() = Tr.use("en")

    @Composable private fun BoxScope.NoArgs() = Text(hintText(HintKind.PLAY))

    @Test fun aComposableWithNoArgumentsFollowsTheMenuLanguage() {
        Tr.use("en")
        rule.setContent { Box { NoArgs() } }
        rule.onNodeWithText("OK Play").assertExists()
        rule.runOnIdle { Tr.use("es") }
        rule.waitForIdle()
        rule.onNodeWithText("OK " + tr("Play")).assertExists()
        rule.onNodeWithText("OK Play").assertDoesNotExist()
    }
}

class PosterMetaFitsTest {
    private val mono = 10

    @Test fun theProgressLineFitsAPosterOfTheLibraryGridInBothLanguages() {
        val m = io.github.pedrubik2000.kumapie.data.Mine(1, "k", "n", "n", "", "", "TV", 12, "CURRENT", 0, 0.0, 0, emptyList(), 2020).copy(progress = 148, episodes = 220)
        try {
            for (l in listOf("en", "es")) {
                Tr.use(l)
                assertTrue(m.progressLine(), m.progressLine().length <= mono)
                assertTrue(m.copy(progress = 3, episodes = null).progressLine().length <= mono)
            }
        } finally { Tr.use("en") }
    }
}
