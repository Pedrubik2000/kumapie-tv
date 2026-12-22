package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListPillTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aSyncedCompletionRefreshesTheOpenPanel() {
        val settings = Settings(RuntimeEnvironment.getApplication())
        settings.prefs.edit().putString("anilist_token", "t").commit()
        AniListSync.resetState()
        var progress = 7
        val api = AniListSync.Api(
            lookup = { 195516 },
            entry = { _, _ -> AniList.Entry("CURRENT", progress = progress, episodes = 12, updatedAt = progress.toLong()) },
            save = { _, _, _, _ -> error("read only") },
            format = { "POINT_10" },
        )
        val sync = AniListSync(settings.prefs, api)
        rule.setContent { AniListPill(settings, 195516, "kitsu:50021", sync) }
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("7/12") == 1 }
        rule.runOnIdle {
            progress = 9
            settings.prefs.edit().putStringSet("alone_seen", setOf("kitsu:50021:9")).apply()
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("9/12") == 1 }
        rule.runOnIdle {
            progress = 7
            settings.prefs.edit().putFloat("alone_pos_kitsu:50021:9", 416f).apply()
        }
        rule.waitForIdle()
        rule.onNodeWithText("9/12").assertExists()
    }

    @Test fun theCountIncludesTheEpisodeWhoseWriteIsStillWaiting() {
        val settings = Settings(RuntimeEnvironment.getApplication())
        settings.prefs.edit().putString("anilist_token", "t").commit()
        AniListSync.resetState()
        val api = AniListSync.Api(
            lookup = { 5 },
            entry = { _, _ -> AniList.Entry("CURRENT", 0.0, 0, 0, "2026-11-20", "", 3) },
            save = { _, _, _, _ -> throw IOException("offline") },
            format = { "POINT_10" },
        )
        val sync = AniListSync(settings.prefs, api = api, scope = CoroutineScope(Dispatchers.Unconfined))
        sync.finished("kitsu:5:1", 1)
        rule.setContent { AniListPill(settings, 5, "kitsu:5", sync) }
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("1/3") == 1 }
        rule.onNodeWithText("1/3").assertExists()
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(t: String) =
    onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().size
