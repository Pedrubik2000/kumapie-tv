package io.github.pedrubik2000.kumapie.desktop

import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object PcCut {
    fun line(src: String, startMs: Long, endMs: Long, opus: Boolean = false): File? = runCatching {
        val wav = pass(src, startMs, endMs, "acodec=s16l,channels=2,samplerate=48000", "wav", ".wav") ?: return@runCatching null
        try {
            val skip = (wav.length() - WAV_HEADER) * 1000 / BYTES_PER_S - (endMs - startMs)
            val codec = if (opus) "acodec=opus,ab=96,channels=2,samplerate=48000" else "acodec=vorb,ab=96,channels=2,samplerate=44100"
            val out = pass(wav.path, skip.coerceAtLeast(0), skip.coerceAtLeast(0) + (endMs - startMs), codec, "ogg", ".ogg") ?: return@runCatching null
            if (opus) runCatching { withoutSkeleton(out.readBytes()) }.onSuccess { out.writeBytes(it) }
            out.takeIf { it.length() > 2048 } ?: run { out.delete(); null }
        } finally { wav.delete() }
    }.getOrNull()

    private fun pass(src: String, startMs: Long, endMs: Long, transcode: String, mux: String, suffix: String): File? {
        val out = File.createTempFile("kumapie-cut-", suffix)
        val done = CountDownLatch(1)
        val mp = Vlc.factory.mediaPlayers().newMediaPlayer()
        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun finished(p: MediaPlayer) = done.countDown()
            override fun stopped(p: MediaPlayer) = done.countDown()
            override fun error(p: MediaPlayer) = done.countDown()
        })
        val dst = out.absolutePath.replace("\\", "/")
        val finished = try {
            mp.media().play(src, ":no-sout-video", ":no-sout-all", ":start-time=${startMs / 1000.0}", ":stop-time=${endMs / 1000.0}",
                ":sout=#transcode{$transcode}:std{access=file,mux=$mux,dst=$dst}") && done.await(60, TimeUnit.SECONDS)
        } finally {
            mp.controls().stop()
            mp.release()
        }
        return out.takeIf { finished && it.length() > 2048 } ?: run { out.delete(); null }
    }

    private const val WAV_HEADER = 44L
    private const val BYTES_PER_S = 48_000L * 2 * 2

    internal fun withoutSkeleton(ogg: ByteArray): ByteArray {
        val pages = generateSequence(0) { at -> at + pageSize(ogg, at) }.takeWhile { it + 27 <= ogg.size && it + 27 + (ogg[it + 26].toInt() and 0xff) <= ogg.size && it + pageSize(ogg, it) <= ogg.size }.map { at -> at to pageSize(ogg, at) }.toList()
        fun serial(at: Int) = (14..17).fold(0L) { v, i -> v or ((ogg[at + i].toLong() and 0xff) shl (8 * (i - 14))) }
        fun body(at: Int) = at + 27 + (ogg[at + 26].toInt() and 0xff)
        val skeleton = pages.firstOrNull { (at, _) -> String(ogg, body(at), minOf(8, ogg.size - body(at)), Charsets.ISO_8859_1) == "fishead\u0000" }?.let { serial(it.first) }
            ?: return ogg
        return pages.filter { (at, _) -> serial(at) != skeleton }.fold(java.io.ByteArrayOutputStream()) { o, (at, n) -> o.apply { write(ogg, at, n) } }.toByteArray()
    }

    private fun pageSize(ogg: ByteArray, at: Int): Int {
        val segments = ogg[at + 26].toInt() and 0xff
        return 27 + segments + (0 until segments).sumOf { ogg[at + 27 + it].toInt() and 0xff }
    }
}
