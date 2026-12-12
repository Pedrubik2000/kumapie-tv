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
        out.takeIf { finished && it.length() > 2048 } ?: run { out.delete(); null }
    }.getOrNull()
}
