package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioChoicesTest {
    @Test fun keepsGroupAndIndexForPlayableAudioOnly() {
        val audio = Format.Builder().setSampleMimeType("audio/mp4a-latm").build()
        val video = Format.Builder().setSampleMimeType("video/avc").build()
        val first = Tracks.Group(TrackGroup("a", audio, audio), false,
            intArrayOf(C.FORMAT_UNSUPPORTED_TYPE, C.FORMAT_HANDLED), booleanArrayOf(false, true))
        val second = Tracks.Group(TrackGroup("b", audio), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(false))
        val picture = Tracks.Group(TrackGroup("v", video), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
        assertEquals(listOf(first to 1, second to 0), audioChoices(Tracks(listOf(first, picture, second))))
    }
}
