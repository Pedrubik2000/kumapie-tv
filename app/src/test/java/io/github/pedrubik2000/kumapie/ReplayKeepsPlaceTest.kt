package io.github.pedrubik2000.kumapie

import androidx.media3.exoplayer.ExoPlayer
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.lang.AloneStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReplayKeepsPlaceTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs

    private fun stream(keeps: Boolean): AloneStream {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        return AloneStream(prefs, null, player, "k:1:2", "series", "S", "S 2", "https://x/y.mkv", "y.mkv", keepsPlace = keeps) {}
    }

    @Test fun aReplayWritesNeitherPlaceNorLastEpisode() {
        stream(false).apply { savePlace(30_000, 1_400_000); leave() }
        assertTrue(prefs.all.keys.none { it.startsWith("alone_pos_") || it.startsWith("alone_last_") })
    }

    @Test fun aNormalPlaybackStillSavesItsPlace() {
        stream(true).savePlace(30_000, 1_400_000)
        assertEquals(30f, prefs.getFloat("alone_pos_k:1:2", 0f))
    }

    @Test fun aReplayStartsAtItsLineEvenUnderTwentySeconds() {
        val q = mapOf("url" to "https://x/y.mkv", "id" to "k:1:2")
        assertEquals(StreamStart.Alone("https://x/y.mkv", 7.0), streamStart(q, prefs, 7.0))
        assertEquals(null, (streamStart(q, prefs, null) as StreamStart.Alone).resumeAt)
    }
}
