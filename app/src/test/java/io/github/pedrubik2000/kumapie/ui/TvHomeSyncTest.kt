package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.test.onAllNodesWithText
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.StreamsMerge
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvHomeSyncTest : TvHomeFixture() {
    private val settings = Settings(RuntimeEnvironment.getApplication())
    private val prefs = settings.prefs
    private val api = Addons(emptyList(), prefs)

    private fun sync(episode: Int, seconds: Int, time: Long) {
        val incoming = JSONObject().put("alone_last_a", """{"id":"a:1:$episode","at":$time}""")
            .put("alone_pos_a:1:$episode", seconds).put("alone_len_a:1:$episode", 1440)
        StreamsMerge.write(prefs, StreamsMerge.streams(StreamsMerge.mine(prefs), incoming))
    }

    private fun visible(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun focusedCardAndPlayFollowIncomingProgressWithoutReopeningHome() {
        prefs.edit().putString("alone_saved", """[{"id":"a","type":"series","name":"Alpha","poster":"","year":""}]""").apply()
        sync(3, 0, 100)
        rule.setContent {
            HomeScreen(api, settings, onShow = {}, onPlay = { _, e -> opened = "${e.id}@${e.resume}" },
                onSettings = {}, onStats = {}, lists = { null })
        }
        rule.waitUntil(5_000) { focused() == RESUME }
        press(DOWN)
        rule.waitUntil(5_000) { visible("Episode 4") }
        sync(7, 78, 200)
        rule.waitUntil(5_000) { visible("Episode 7") && visible("22 min left") }
        sync(7, 360, 300)
        rule.waitUntil(5_000) { visible("18 min left") }
        assertEquals("Alpha", focused())
        press(OK)
        assertEquals("a:1:7@360.0", opened)
    }
}
