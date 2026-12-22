package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.media3.common.Tracks
import org.junit.Rule
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.player.cuesNow
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land")
class TabletPlayerTest {
    @get:Rule val rule = createComposeRule()
    private var at = 0L
    private var playing = false
    private var reports = 0
    private val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { self, method, args ->
        when (method.name) {
            "equals" -> self === args[0]
            "hashCode" -> System.identityHashCode(self)
            "getCurrentTracks" -> Tracks.EMPTY
            "getDuration" -> 150000L
            "getCurrentPosition" -> at
            "isPlaying", "getPlayWhenReady" -> playing
            "getPlaybackState" -> if (at >= 150000L) Player.STATE_ENDED else Player.STATE_READY
            "getPlaybackParameters" -> PlaybackParameters.DEFAULT
            "seekTo" -> { at = args.last() as Long; null }
            "play" -> { playing = true; null }
            "pause" -> { playing = false; null }
            else -> null
        }
    } as Player

    private fun controller(): SceneController {
        val api = Proxy.newProxyInstance(Backend::class.java.classLoader, arrayOf(Backend::class.java)) { _, method, _ ->
            if (method.name == "progress") reports++
            null
        } as Backend
        val lines = listOf(1.0, 86.0, 88.0, 99.0, 148.0).mapIndexed { i, start ->
            val cue = Cue(start, start + 2, listOf(Segment("line $i", null)))
            Scene("s$i", i, start, start + 2, true, 0, false, listOf(cue), emptyList(), emptyMap())
        }
        val ep = EpisodeDetail("test", "Test", "1", "ja", 150.0, "", 87.0, lines, emptyMap())
        return SceneController(ep, player, Settings(RuntimeEnvironment.getApplication()), api, reversibleTiming = true).also { it.begin(true) }
    }

    @Test fun tabletSettingsKeepTheFilterChoiceAndExpandInPlace() {
        val ctl = controller()
        if (ctl.pauseAtSceneStart) ctl.togglePauseAtSceneStart()
        if (ctl.pauseAtSceneEnd) ctl.togglePauseAtSceneEnd()
        if (!ctl.playThroughKnown) ctl.togglePlayThroughKnown()
        var step by mutableIntStateOf(10)
        rule.setContent {
            TabletPanel(ctl, player, Modifier.width(400.dp), false, {}, {}, step, { step = it },
                null, null, null, null, {}, {}, {})
        }
        rule.onNodeWithText("Requires auto-pause").assertExists()
        rule.onNodeWithText("Pause after each line").performClick()
        rule.onNodeWithText("Requires auto-pause").assertDoesNotExist()
        assertTrue(ctl.playThroughKnown)
        rule.onNodeWithText("Jump by").performClick()
        rule.onNodeWithText("15 s").performClick()
        assertEquals(15, step)
        assertFalse(playing)
    }

    @Test fun actualButtonsMoveByTheDisplayedStep() {
        val ctl = controller()
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                TabletTransport(15, ctl::togglePlay) { ctl.seekTo(ctl.position + it, precise = true) }
            }
        }
        rule.onNodeWithContentDescription("Forward 15 s").performClick()
        assertEquals(102000L, at)
        rule.onNodeWithContentDescription("Back 15 s").performClick()
        assertEquals(87000L, at)
        assertFalse(playing)
    }

    @Test fun exactJumpsIgnoreNearbyLinesAndKeepPause() {
        val ctl = controller()
        for (step in STEP_SECONDS) for (sign in listOf(-1, 1)) {
            val target = 87.0 + sign * step
            ctl.seekTo(target, precise = true)
            ctl.tick()
            assertEquals(target, ctl.position, 0.001)
            assertFalse(playing)
            ctl.seekTo(87.0, precise = true)
        }
        ctl.seekTo(87.075, precise = true)
        assertEquals(87075L, at)
        ctl.seekTo(-5.0, precise = true)
        assertEquals(0L, at)
        ctl.seekTo(170.0, precise = true)
        assertEquals(149999L, at)
        assertFalse(playing)
    }

    @Test fun previewIgnoresAutoPauseAndDoesNotAdvanceLastLine() {
        val ctl = controller()
        ctl.seekTo(149.0, precise = true)
        ctl.shift(0.5)
        val cue = requireNotNull(ctl.currentCue())
        ctl.preview.start(cue.start, cue.end)
        assertEquals(148500L, at)
        assertTrue(playing)
        ctl.tick()
        assertEquals("line 4", ctl.cuesNow().single().text)
        assertEquals(149.0, ctl.position, 0.0)
        at = 150000
        ctl.tick()
        assertFalse(playing)
        assertNull(ctl.preview.origin)
        assertEquals(149000L, at)
        assertFalse(ctl.wasSeen(ctl.scene))
        ctl.report()
        assertEquals(0, reports)
    }

    @Test fun resetRestoresLineThatCrossedZero() {
        val ctl = controller()
        ctl.shift(-2.0)
        ctl.shift(2.0)
        assertEquals(1.0, ctl.scenes.first().cues.first().start, 0.001)
        assertFalse(ctl.preview.canPlay(151.0, 152.0))
        assertFalse(ctl.preview.canPlay(-2.0, -0.5))
        assertTrue(ctl.preview.canPlay(-0.5, 1.0))
    }

    @Test fun interruptedPreviewRestoresOriginalPause() {
        val ctl = controller()
        ctl.preview.start(86.0, 88.0)
        at = 86100
        ctl.tick()
        ctl.preview.stop()
        ctl.preview.stop()
        assertEquals(87000L, at)
        assertFalse(playing)
        assertEquals(1, ctl.index)
    }
}
