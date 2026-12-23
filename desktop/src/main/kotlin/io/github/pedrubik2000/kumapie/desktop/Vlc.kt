package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer
import javax.swing.SwingUtilities
import org.jetbrains.skia.Rect as SkRect

object Vlc {
    private val folder = (System.getenv("KUMAPIE_VLC") ?: System.getProperty("kumapie.vlc"))?.takeIf { it.isNotBlank() }
        ?: System.getProperty("compose.application.resources.dir")?.let { java.io.File(it, "vlc") }?.takeIf { java.io.File(it, "libvlc.dll").isFile }?.path

    val factory: MediaPlayerFactory by lazy {
        folder?.let { System.setProperty("jna.library.path", it) }
        val found = NativeDiscovery().discover()
        check(found) { tr("libVLC not found: reinstall kumapie, or install VLC 3") }
        MediaPlayerFactory(*listOfNotNull("--no-video-title-show", "--quiet", "--no-sub-autodetect-file", "--audio-language=ja,jpn", "--no-audio".takeIf { System.getProperty("kumapie.shot") != null }).toTypedArray())
    }
}

internal val ENGLISH = Regex("""(?i)\b(english|eng|en)\b""")
private val PARTIAL = Regex("""(?i)sign|song|forced""")
private val JAPANESE_AUDIO = Regex("""(?i)japanese|\bjpn\b|\bja\b|日本語""")

internal fun japaneseAudio(tracks: List<Pair<Int, String>>): Int? = tracks.firstOrNull { JAPANESE_AUDIO.containsMatchIn(it.second) }?.first

class VlcPlayer : ExoPlayer {
    @Volatile var reachedEnd = false
        private set
    private val mp = Vlc.factory.mediaPlayers().newEmbeddedMediaPlayer()
    var frame: Image? = null
        private set
    private val old = ArrayDeque<Image>()
    private var info: ImageInfo? = null
    private var bytes = ByteArray(0)
    private var rowBytes = 0
    private var speed = 1f
    @Volatile override var playWhenReady = false
        private set

    init {
        mp.videoSurface().set(Vlc.factory.videoSurfaces().newVideoSurface(object : BufferFormatCallback {
            override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                val scale = minOf(1f, 1920f / sourceWidth)
                val w = (sourceWidth * scale).toInt() and 1.inv()
                val h = (sourceHeight * scale).toInt() and 1.inv()
                rowBytes = w * 4
                bytes = ByteArray(rowBytes * h)
                val visible = mp.media().info().videoTracks().firstOrNull()?.height()?.takeIf { it in 1..sourceHeight }
                val shown = visible?.let { (it * scale).toInt().coerceAtMost(h) } ?: h
                info = ImageInfo(w, shown, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
                return RV32BufferFormat(w, h)
            }
            override fun newFormatSize(bufferWidth: Int, bufferHeight: Int, displayWidth: Int, displayHeight: Int) {}
            override fun allocatedBuffers(buffers: Array<out ByteBuffer>) {}
        }, object : RenderCallback {
            override fun lock(mediaPlayer: MediaPlayer) {}
            override fun unlock(mediaPlayer: MediaPlayer) {}
            override fun display(mediaPlayer: MediaPlayer, nativeBuffers: Array<out ByteBuffer>, bufferFormat: BufferFormat, displayWidth: Int, displayHeight: Int) {
                val inf = info ?: return
                nativeBuffers[0].duplicate().apply { rewind() }.get(bytes, 0, minOf(bytes.size, nativeBuffers[0].capacity()))
                val image = Image.makeRaster(inf, bytes, rowBytes)
                SwingUtilities.invokeLater {
                    frame?.let { old.addLast(it) }
                    frame = image
                    while (old.size > 3) old.removeFirst().close()
                }
            }
        }, true))
    }

    override val currentPosition: Long get() = mp.status().time().coerceAtLeast(0)
    override val isPlaying: Boolean get() = mp.status().isPlaying
    override val duration: Long get() = mp.status().length()
    override val playerError: Throwable? get() =
        if (mp.status().state() == uk.co.caprica.vlcj.player.base.State.ERROR) IllegalStateException("VLC playback failed") else null
    override val playbackState: Int get() = when {
        mp.status().state() == uk.co.caprica.vlcj.player.base.State.ENDED -> Player.STATE_ENDED
        playWhenReady && !isPlaying -> Player.STATE_BUFFERING
        else -> Player.STATE_READY
    }
    override val playbackParameters get() = PlaybackParameters(speed)
    val seekable: Boolean get() = mp.status().isSeekable

    fun open(url: String) { mp.media().startPaused(url) }

    var englishOn by androidx.compose.runtime.mutableStateOf(false)
        private set

    @Volatile var showSubs = false
        set(v) {
            field = v
            mp.submit {
                val track = if (v) subTrack() else -1
                android.util.Log.i("kumapie", "player subtitles: track $track of ${mp.subpictures().trackDescriptions().map { "${it.id()}=${it.description()}" }}")
                mp.subpictures().setTrack(track)
                englishOn = track != -1
                if (track != -1 && mp.status().isSeekable) mp.controls().setTime(mp.status().time())
            }
        }

    private fun subTrack(): Int {
        val tracks = mp.subpictures().trackDescriptions().filter { it.id() != -1 }.sortedBy { PARTIAL.containsMatchIn(it.description().orEmpty()) }
        return tracks.firstOrNull { ENGLISH.containsMatchIn(it.description().orEmpty()) }?.id() ?: -1
    }

    var audioTracks by androidx.compose.runtime.mutableStateOf<List<Pair<Int, String>>>(emptyList())
        private set
    var audioTrack by androidx.compose.runtime.mutableIntStateOf(-1)
        private set

    fun loadAudio(pickJapanese: Boolean) = mp.submit {
        val tracks = mp.audio().trackDescriptions().filter { it.id() != -1 }.map { it.id() to it.description().orEmpty() }
        audioTracks = tracks
        val pick = japaneseAudio(tracks).takeIf { pickJapanese && tracks.size > 1 }
        if (pick != null && pick != mp.audio().track()) mp.audio().setTrack(pick)
        audioTrack = mp.audio().track()
        android.util.Log.i("kumapie", "player audio: track $audioTrack of $tracks")
    }

    fun setAudio(id: Int) = mp.submit { mp.audio().setTrack(id); audioTrack = mp.audio().track() }

    init {
        mp.events().addMediaPlayerEventListener(object : uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter() {
            override fun finished(mediaPlayer: MediaPlayer) { reachedEnd = true }

            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) {
                if (type == uk.co.caprica.vlcj.media.TrackType.TEXT && id != -1 && !showSubs) mediaPlayer.submit { mediaPlayer.subpictures().setTrack(-1) }
            }
        })
    }

    fun snapshot(file: java.io.File, width: Int): Boolean {
        val img = frame ?: return false
        val h = img.height * width / img.width
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(width, h)
        surface.canvas.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(width.toFloat(), h.toFloat()))
        val data = surface.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 85) ?: return false
        surface.close()
        file.writeBytes(data.bytes)
        return true
    }

    override fun seekTo(positionMs: Long) { mp.controls().setTime(positionMs) }
    override fun play() { playWhenReady = true; mp.controls().play() }
    override fun pause() { playWhenReady = false; mp.controls().setPause(true) }
    override fun setPlaybackSpeed(speed: Float) { this.speed = speed; mp.controls().setRate(speed) }
    var volume: Int
        get() = mp.audio().volume()
        set(v) { mp.audio().setVolume(v.coerceIn(0, 150)) }

    fun release() {
        mp.controls().stop()
        mp.release()
        SwingUtilities.invokeLater { old.forEach { it.close() }; old.clear(); frame?.close(); frame = null }
    }
}

@Composable
fun VideoFrame(player: VlcPlayer, modifier: Modifier) {
    var vsync by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player) { while (true) withFrameNanos { vsync = it } }
    Canvas(modifier.background(Color.Black)) {
        vsync
        val img = player.frame ?: return@Canvas
        val scale = minOf(size.width / img.width, size.height / img.height)
        val w = img.width * scale
        val h = img.height * scale
        drawIntoCanvas {
            it.skiaCanvas.drawImageRect(img, SkRect.makeWH(img.width.toFloat(), img.height.toFloat()),
                SkRect.makeXYWH((size.width - w) / 2, (size.height - h) / 2, w, h),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE), null, true)
        }
    }
}
