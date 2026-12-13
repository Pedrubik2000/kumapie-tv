package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AudioPickTest {
    @Test
    fun japaneseAudioPicksTheJapaneseTrack() {
        assertEquals(2, japaneseAudio(listOf(1 to "Stereo - [English]", 2 to "Stereo - [Japanese]")))
        assertEquals(4, japaneseAudio(listOf(3 to "eng", 4 to "Audio jpn")))
        assertNull(japaneseAudio(listOf(1 to "Track 1", 2 to "Track 2 - [English]")))
    }
}
