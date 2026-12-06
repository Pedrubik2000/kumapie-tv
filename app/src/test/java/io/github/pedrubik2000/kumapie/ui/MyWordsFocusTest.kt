package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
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
import io.github.pedrubik2000.kumapie.lang.LoggedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class MyWordsFocusTest {
    @get:Rule val rule = createComposeRule()

    private fun w(word: String, last: Long, looks: Int) = LoggedWord(word, "the $word line", "meaning of $word", "alone:k:1:2", "Show", "Ep 2", 61.0, last, looks, false)
    private fun press(vararg keys: Long) = keys.map(::Key).forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }
    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString(" ")

    @Test fun downMovesThroughTheWordsTheRightSideFollowsAndOkReplaysTheFocusedOne() {
        val played = mutableListOf<String>()
        rule.setContent { MyWordsSection(listOf(w("aa", 3, 1), w("bb", 2, 1), w("cc", 1, 1))) { played += it.word } }
        rule.onNodeWithText("Recent").requestFocus()
        press(Key.DirectionDown.keyCode)
        rule.onNodeWithText("the aa line", substring = true).assertExists()
        press(Key.DirectionDown.keyCode, Key.DirectionDown.keyCode, Key.DirectionDown.keyCode)
        rule.onNodeWithText("meaning of cc").assertExists()
        press(Key.DirectionCenter.keyCode)
        assertEquals(listOf("cc"), played)
    }

    @Test fun okOnAFilterSortsTheListAndUpFromTheFirstWordReachesTheFilters() {
        rule.setContent { MyWordsSection(listOf(w("aa", 3, 1), w("bb", 2, 5))) {} }
        rule.onNodeWithText("Recent").requestFocus()
        press(Key.DirectionRight.keyCode, Key.DirectionCenter.keyCode, Key.DirectionDown.keyCode)
        rule.onNodeWithText("meaning of bb").assertExists()
        press(Key.DirectionUp.keyCode)
        assertEquals("Most looked up", focused())
    }


    private fun stats() = io.github.pedrubik2000.kumapie.data.Stats(emptyMap(), 60.0, 60.0, 60.0, 1, 3, 9, 4, 2, emptyList(), 0,
        listOf(io.github.pedrubik2000.kumapie.data.ShowProgress("Show", 3, 9)))

    private fun page(words: Int) {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val log = io.github.pedrubik2000.kumapie.lang.WordLog.of(app)
        repeat(words) { log.look(w("w$it", it.toLong(), 1)) }
        val first = androidx.compose.ui.focus.FocusRequester()
        rule.setContent { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(top = 200.dp)) { StatsScroll { StatsContent(stats(), first) } } }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("$words").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun texts(n: androidx.compose.ui.semantics.SemanticsNode): String =
        (n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ").orEmpty() + " " + n.children.joinToString(" ") { texts(it) }).trim()

    private fun where(): String = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.let(::texts).orEmpty()

    private fun downUntil(max: Int, hit: (String) -> Boolean): List<String> {
        val seen = ArrayList<String>()
        repeat(max) { if (seen.lastOrNull()?.let(hit) != true) { press(Key.DirectionDown.keyCode); seen += where() } }
        return seen
    }

    @Test fun downFromTheThirtyDaysEntersMyWordsAtItsSelectedChipAndPastTheLastWordReachesLinesAndWords() {
        page(6)
        val toWords = downUntil(8) { it.contains("Recent") || it.contains("01 ") }
        assertTrue("never entered My words: $toWords", toWords.last().let { it.contains("Recent") || it.contains("01 ") })
        repeat(5) { press(Key.DirectionDown.keyCode) }
        assertTrue("not on the last word: ${where()}", where().contains("w0"))
        val past = downUntil(1) { true }
        assertTrue("never reached Lines and words: $past", listOf("Lines heard", "Words looked up", "Marked known").any { past.last().contains(it) })
    }

    @Test fun focusOnAWordKeepsTheSectionTitleAndFiltersOnScreen() {
        page(6)
        downUntil(8) { it.contains("Recent") || it.contains("01 ") }
        press(Key.DirectionDown.keyCode, Key.DirectionDown.keyCode, Key.DirectionDown.keyCode)
        val chips = rule.onAllNodesWithText("Recent")[0].fetchSemanticsNode().boundsInRoot
        val listTop = with(rule.density) { 280.dp.toPx() }
        assertTrue("chips hidden: $chips above $listTop", chips.top >= listTop)
        assertTrue("on a word: ${where()}", where().contains("w"))
    }

    @Test fun downFromAChipKeepsTheFocusedWordOnScreenAndNeverScrollsThePageBackUp() {
        page(6)
        downUntil(8) { it.contains("Recent") || it.contains("01 ") }
        rule.onAllNodesWithText("Recent")[0].requestFocus()
        rule.waitForIdle()
        val before = rule.onAllNodesWithText("Recent")[0].fetchSemanticsNode().boundsInRoot
        press(Key.DirectionDown.keyCode)
        val row = rule.onAllNodes(isFocused()).fetchSemanticsNodes().first().boundsInRoot
        val after = rule.onAllNodesWithText("Recent")[0].fetchSemanticsNode().boundsInRoot
        val listTop = with(rule.density) { 280.dp.toPx() }
        val rootBottom = rule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("row off screen: $row (list top $listTop, bottom $rootBottom), chips $before -> $after", row.top >= listTop && row.bottom <= rootBottom)
        assertEquals("page moved: $before -> $after", before.top, after.top, 1f)
    }
}
