package io.github.pedrubik2000.kumapie.desktop

import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class BundledVlcTest {
    @Test
    fun bundledLibVlcParsesAClip() {
        val dir = File("appResources/windows/vlc").absoluteFile.takeIf { File(it, "libvlc.dll").isFile } ?: return
        val clip = System.getenv("KUMAPIE_TEST_CLIP")?.takeIf { File(it).isFile } ?: return
        System.setProperty("jna.library.path", dir.path)
        assertTrue(NativeDiscovery().discover())
        val factory = MediaPlayerFactory("--quiet", "--no-audio", "--vout=dummy")
        val player = factory.mediaPlayers().newMediaPlayer()
        try {
            assertTrue(player.media().startPaused(clip))
            val until = System.currentTimeMillis() + 15_000
            while (player.status().length() <= 0 && System.currentTimeMillis() < until) Thread.sleep(100)
            println("vlc ${factory.application().version()} length ${player.status().length()} ms from ${dir.path}")
            assertTrue(player.status().length() > 0)
        } finally {
            player.release()
            factory.release()
        }
    }
}
