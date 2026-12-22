package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.pedrubik2000.kumapie.player.DiscussionButton
import io.github.pedrubik2000.kumapie.player.EpisodeDiscussion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DiscussionButtonTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pauseBeforeOpening() {
        val events = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) { events.add(uri) }
        }
        val talk = EpisodeDiscussion("Sousou no Frieren", 3)
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                DiscussionButton(talk, { events.add("pause") }, { it.search }) { label, open -> GlassChip(label, false, open) }
            }
        }
        rule.onNodeWithText("Reddit discussion").performClick()
        rule.waitUntil(5_000) { events.size == 2 }
        assertEquals(listOf("pause", talk.search), events)
    }
}
