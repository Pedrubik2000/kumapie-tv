package io.github.pedrubik2000.kumapie.ui

import android.view.KeyEvent
import io.github.pedrubik2000.kumapie.player.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EndCardTest {
    private val jump = EpisodeJump(10, canNext = true, canPrev = true) { _, _, _ -> }

    @Test fun rightOnTheLastLineOpensTheNextCard() = assertEquals(1, opensCard(Action.NEXT_SCENE, 322, 322, false, jump))

    @Test fun rightBeforeTheLastLineStepsAsToday() = assertNull(opensCard(Action.NEXT_SCENE, 321, 322, false, jump))

    @Test fun skipHasPriorityOverTheCard() = assertNull(opensCard(Action.NEXT_SCENE, 322, 322, true, jump))

    @Test fun leftOnLineOneOpensThePreviousCard() = assertEquals(-1, opensCard(Action.PREVIOUS_SCENE, 0, 322, false, jump))

    @Test fun noPreviousEpisodeKeepsTheRestart() = assertNull(opensCard(Action.PREVIOUS_SCENE, 0, 322, false, EpisodeJump(1, true, false) { _, _, _ -> }))

    @Test fun noJumpNoCard() = assertNull(opensCard(Action.NEXT_SCENE, 322, 322, false, null))

    @Test fun heldRightOnTheCardIsIgnored() {
        assertNull(cardKey(KeyEvent.KEYCODE_DPAD_RIGHT, 1, 1, true))
        assertEquals(CardKey.GO, cardKey(KeyEvent.KEYCODE_DPAD_RIGHT, 0, 1, true))
    }

    @Test fun nextCardKeys() {
        assertEquals(CardKey.GO, cardKey(KeyEvent.KEYCODE_DPAD_CENTER, 0, 1, true))
        assertEquals(CardKey.BACK_TO_LINE, cardKey(KeyEvent.KEYCODE_DPAD_LEFT, 0, 1, true))
        assertEquals(CardKey.CLOSE, cardKey(KeyEvent.KEYCODE_BACK, 0, 1, true))
    }

    @Test fun previousCardMirrors() {
        assertEquals(CardKey.GO, cardKey(KeyEvent.KEYCODE_DPAD_LEFT, 0, -1, true))
        assertEquals(CardKey.BACK_TO_LINE, cardKey(KeyEvent.KEYCODE_DPAD_RIGHT, 0, -1, true))
    }

    @Test fun noTargetOffersOnlyBack() {
        assertNull(cardKey(KeyEvent.KEYCODE_DPAD_RIGHT, 0, 1, false))
        assertNull(cardKey(KeyEvent.KEYCODE_DPAD_CENTER, 0, 1, false))
        assertEquals(CardKey.CLOSE, cardKey(KeyEvent.KEYCODE_BACK, 0, 1, false))
    }

    @Test fun aStreamWithoutLinesKeepsTheOldKeys() {
        assertNull(opensCard(Action.NEXT_SCENE, 0, -1, false, jump))
        assertNull(opensCard(Action.PREVIOUS_SCENE, 0, -1, false, jump))
    }

    @Test fun anIdWithoutANumberShowsNoNumber() {
        assertEquals("Past the last line", cardEyebrow(1, null))
        assertEquals("Before the first line", cardEyebrow(-1, null))
        assertEquals("End of episode 10 · past the last line", cardEyebrow(1, 10))
        assertEquals("Next episode", cardTitle(1, null, true))
    }

    @Test fun aFailedStepSaysThereIsNone() {
        assertEquals("No next episode", cardTitle(1, 11, false))
        assertEquals("No previous episode", cardTitle(-1, 9, false))
        assertEquals("Next: episode 11", cardTitle(1, 11, true))
    }
}
