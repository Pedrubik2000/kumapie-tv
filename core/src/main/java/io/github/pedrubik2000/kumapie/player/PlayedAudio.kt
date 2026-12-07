package io.github.pedrubik2000.kumapie.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlayedAudio(private val seconds: Int = 90) {
    class Pcm(val samples: ShortArray, val rate: Int)

    private class Run(val first: Long, val startUs: Long)

    private var ring = ShortArray(0)
    private var rate = 0
    private var written = 0L
    private val runs = ArrayDeque<Run>()

    @Synchronized fun start(mediaUs: Long, sampleRate: Int) {
        if (sampleRate != rate) {
            rate = sampleRate
            ring = ShortArray(seconds * sampleRate)
            written = 0
            runs.clear()
        }
        runs.addLast(Run(written, mediaUs))
    }

    @Synchronized fun stop() {
        runs.addLast(Run(written, C.TIME_UNSET))
    }

    @Synchronized fun clear() {
        written = 0
        runs.clear()
    }

    @Synchronized fun add(samples: ShortArray, n: Int) {
        if (runs.isEmpty() || ring.isEmpty() || runs.last().startUs == C.TIME_UNSET) return
        for (i in 0 until n) ring[((written + i) % ring.size).toInt()] = samples[i]
        written += n
        while (runs.size > 1 && runs[1].first <= written - ring.size) runs.removeFirst()
    }

    @Synchronized fun range(startMs: Long, endMs: Long): Pcm? {
        if (endMs <= startMs || ring.isEmpty()) return null
        for (i in runs.indices.reversed()) {
            val run = runs[i]
            if (run.startUs == C.TIME_UNSET) continue
            val end = runs.getOrNull(i + 1)?.first ?: written
            val pad = PAD_MS * rate / 1000
            val wantFrom = run.first + (startMs * 1000 - run.startUs) * rate / 1_000_000
            val wantTo = run.first + (endMs * 1000 - run.startUs) * rate / 1_000_000
            val from = maxOf(wantFrom, run.first, written - ring.size)
            val to = minOf(wantTo, end)
            if (from <= wantFrom + pad && to >= wantTo - pad && to > from) {
                return Pcm(ShortArray((to - from).toInt()) { ring[((from + it) % ring.size).toInt()] }, rate)
            }
        }
        return null
    }

    @Synchronized fun describe(): String = "rate $rate, written ${written * 1000 / maxOf(rate, 1)} ms, runs " +
        runs.joinToString { r -> if (r.startUs == C.TIME_UNSET) "stop@${r.first}" else "${r.startUs / 1000} ms@${r.first}" }

    companion object {
        const val PAD_MS = 250L
        val now = PlayedAudio()

        fun wav(pcm: Pcm, out: File) {
            val data = pcm.samples.size * 2
            val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray()).put("fmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(pcm.rate).putInt(pcm.rate * 2).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(data)
            pcm.samples.forEach { b.putShort(it) }
            out.writeBytes(b.array())
        }
    }
}

@OptIn(UnstableApi::class)
class PlayedTap(private val played: PlayedAudio = PlayedAudio.now) : BaseAudioProcessor() {
    private var step = 1
    private var channels = 1
    private var recording = false
    private var acc = 0L
    private var accN = 0
    private var out = ShortArray(0)
    private var raw = ShortArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat = inputAudioFormat

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val f = inputAudioFormat
        recording = f.encoding == C.ENCODING_PCM_16BIT && f.sampleRate > 0 && f.channelCount in 1..2 && streamMetadata.positionOffsetUs != C.TIME_UNSET
        acc = 0
        accN = 0
        if (!recording) return played.stop()
        channels = f.channelCount
        step = if (f.sampleRate >= HALVE_FROM) 2 else 1
        played.start(streamMetadata.positionOffsetUs, f.sampleRate / step)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        if (recording) record(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        replaceOutputBuffer(size).put(inputBuffer).flip()
    }

    private fun record(b: ByteBuffer) {
        val frames = b.remaining() / (2 * channels)
        val count = frames * channels
        if (raw.size < count) raw = ShortArray(count)
        b.asShortBuffer().get(raw, 0, count)
        if (out.size < frames) out = ShortArray(frames)
        var n = 0
        var k = 0
        repeat(frames) {
            repeat(channels) { acc += raw[k++] }
            if (++accN == step) {
                out[n++] = (acc / (step * channels)).toInt().toShort()
                acc = 0
                accN = 0
            }
        }
        played.add(out, n)
    }

    private companion object {
        const val HALVE_FROM = 32_000
    }
}
