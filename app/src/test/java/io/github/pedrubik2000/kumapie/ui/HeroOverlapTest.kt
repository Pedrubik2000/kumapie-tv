package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.Mine
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class HeroOverlapTest {
    @get:Rule val rule = createComposeRule()

    private fun bottomOf(title: String): Pair<Float, Float> {
        val m = Mine(1, "1", title, title, "", "", "TV", 13, "CURRENT", 2, 7.0, 76, listOf("Action"), 2010)
        rule.setContent { Box(Modifier.width(320.dp).height(HERO_BUDGET).padding(top = 12.dp)) { InfoText(title, "13 episodes · 2010", TitleDifficulty(3.3, 1, null, null), null) } }
        val bottom = rule.onNodeWithText("Difficulty", substring = true).fetchSemanticsNode().boundsInRoot.bottom
        return bottom to rule.density.run { HERO_BUDGET.toPx() }
    }

    @Test fun aVeryLongTitleKeepsTheInfoInsideItsBox() {
        val (long, budget) = bottomOf("パンティ&ストッキングwithガーターベルト パンティ&ストッキングwithガーターベルト")
        assertTrue("hero bottom $long over budget $budget", long <= budget)
    }


    private companion object { val HERO_BUDGET = 112.dp }
}
