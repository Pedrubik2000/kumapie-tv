package io.github.pedrubik2000.kumapie.desktop

import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object PcCut {
    fun line(src: String, startMs: Long, endMs: Long, opus: Boolean = false): File? = runCatching {
        val out = File.createTempFile("kumapie-cut-", ".ogg")
        val done = CountDownLatch(1)
        val mp = Vlc.factory.mediaPlayers().newMediaPlayer()
        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun finished(p: MediaPlayer) = done.countDown()
            override fun stopped(p: MediaPlayer) = done.countDown()
            override fun error(p: MediaPlayer) = done.countDown()
        })
        val dst = out.absolutePath.replace("\\", "/")
        val finished = try {
            mp.media().play(
                src,
                ":no-sout-video",
                ":start-time=${startMs / 1000.0}",
                ":stop-time=${endMs / 1000.0}",
                ":sout=#transcode{" + (if (opus) "acodec=opus,ab=96,channels=2,samplerate=48000" else "acodec=vorb,ab=96,channels=2,samplerate=44100") + "}:std{access=file,mux=ogg,dst=$dst}",
            ) && done.await(60, TimeUnit.SECONDS)
        } finally {
            mp.controls().stop()
            mp.release()
        }
        if (finished && opus) runCatching { withoutSkeleton(out.readBytes()) }.onSuccess { out.writeBytes(it) }
        out.takeIf { finished && it.length() > 2048 } ?: run { out.delete(); null }
    }.getOrNull()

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
