package io.github.pedrubik2000.kumapie.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The ring of played PCM: media time -> sample, across flushes (seeks) and what it no longer holds. */
class PlayedAudioTest {
    private fun ramp(from: Int, n: Int) = ShortArray(n) { (from + it).toShort() }

    @Test fun sampleAtMediaTime() {
        val p = PlayedAudio(seconds = 10)
        p.start(5_000_000, 1000)
        p.add(ramp(0, 3000), 3000)
        val pcm = requireNotNull(p.range(6_000, 6_500))
        assertEquals(1000, pcm.rate)
        assertEquals(500, pcm.samples.size)
        assertEquals(1000.toShort(), pcm.samples.first())
        assertEquals(1499.toShort(), pcm.samples.last())
    }

    @Test fun notPlayedYetOrBeforeTheStart() {
        val p = PlayedAudio(seconds = 10)
        p.start(5_000_000, 1000)
        p.add(ramp(0, 3000), 3000)
        assertNull("ends after what was played", p.range(7_500, 8_500))
        assertNull("starts before the run", p.range(4_700, 5_500))
    }

    @Test fun onlyTheQuarterSecondPadMayBeMissing() {
        val p = PlayedAudio(seconds = 10)
        p.start(5_000_000, 1000)
        p.add(ramp(0, 3000), 3000)
        val paused = requireNotNull(p.range(7_000, 8_200))
        assertEquals(2000.toShort(), paused.samples.first())
        assertEquals(1000, paused.samples.size)
        assertEquals(0.toShort(), requireNotNull(p.range(4_800, 5_500)).samples.first())
    }

    @Test fun aSeekGapIsNeverJoined() {
        val p = PlayedAudio(seconds = 10)
        p.start(0, 1000)
        p.add(ramp(0, 2000), 2000)
        p.start(30_000_000, 1000)
        p.add(ramp(10_000, 2000), 2000)
        assertNull("across the seek", p.range(1_500, 30_500))
        assertNull("time skipped by the seek", p.range(10_000, 11_000))
        assertEquals(10_500.toShort(), requireNotNull(p.range(30_500, 31_000)).samples.first())
        assertEquals(1_500.toShort(), requireNotNull(p.range(1_500, 2_000)).samples.first())
    }

    @Test fun backAfterASeekTakesTheLatestPlay() {
        val p = PlayedAudio(seconds = 10)
        p.start(0, 1000)
        p.add(ramp(0, 2000), 2000)
        p.start(0, 1000)
        p.add(ramp(20_000, 2000), 2000)
        assertEquals(20_500.toShort(), requireNotNull(p.range(500, 1_000)).samples.first())
    }

    @Test fun overwrittenIsGone() {
        val p = PlayedAudio(seconds = 2)
        p.start(0, 1000)
        p.add(ramp(0, 5000), 5000)
        assertNull(p.range(1_000, 2_000))
        assertEquals(3_500.toShort(), requireNotNull(p.range(3_500, 4_000)).samples.first())
    }

    @Test fun stoppedOrClearedHoldsNothingNew() {
        val p = PlayedAudio(seconds = 10)
        p.start(0, 1000)
        p.add(ramp(0, 1000), 1000)
        p.stop()
        p.add(ramp(0, 1000), 1000)
        assertNull(p.range(500, 1_500))
        p.clear()
        assertNull(p.range(0, 500))
    }

    @Test fun tapRecordsMonoAtHalfRateFromTheFlushPosition() {
        val p = PlayedAudio(seconds = 10)
        val tap = PlayedTap(p)
        tap.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        tap.flush(AudioProcessor.StreamMetadata.Builder().setPositionOffsetUs(2_000_000).build())
        val frames = 48_000
        val b = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        repeat(frames) { b.putShort((it / 2).toShort()).putShort((it / 2 + 2).toShort()) }
        b.flip()
        tap.queueInput(b)
        assertEquals("passes the PCM on", frames * 4, tap.output.remaining())
        val pcm = requireNotNull(p.range(2_500, 2_501))
        assertEquals(24_000, pcm.rate)
        assertEquals(12_001.toShort(), pcm.samples[0])
        assertNull(p.range(2_500, 3_300))
    }

    @Test fun surroundIsNotRecorded() {
        val p = PlayedAudio(seconds = 10)
        val tap = PlayedTap(p)
        tap.configure(AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT))
        tap.flush(AudioProcessor.StreamMetadata.Builder().setPositionOffsetUs(0).build())
        val b = ByteBuffer.allocateDirect(48_000 * 12).order(ByteOrder.nativeOrder())
        tap.queueInput(b)
        assertEquals("still passes it on", 48_000 * 12, tap.output.remaining())
        assertNull(p.range(0, 500))
    }

    @Test fun wavHeader() {
        val f = File.createTempFile("played", ".wav")
        PlayedAudio.wav(PlayedAudio.Pcm(ramp(0, 10), 24_000), f)
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(64, f.length())
        assertEquals(24_000, b.getInt(24))
        assertEquals(20, b.getInt(40))
        f.delete()
    }
}
