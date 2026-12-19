package io.github.pedrubik2000.kumapie.player

import android.content.Context
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

fun videoPlayer(context: Context, lang: String?): ExoPlayer {
    val owner = Any()
    return ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
    ) {
        out += object : MediaCodecAudioRenderer(context, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink) {
            override fun getCodecMaxInputSize(codecInfo: MediaCodecInfo, format: Format, streamFormats: Array<Format>): Int =
                super.getCodecMaxInputSize(codecInfo, format, streamFormats)
                    .let { if (format.sampleMimeType == MimeTypes.AUDIO_FLAC) maxOf(it, 1 shl 20) else it }
        }
    }

    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams).setAudioProcessors(arrayOf(PlayedTap())).build()
}.setEnableDecoderFallback(true)).setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
    io.github.pedrubik2000.kumapie.torrent.torrentAware(context, owner))).setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder()
    .setTargetBufferBytes(BUFFER_BYTES).setPrioritizeTimeOverSizeThresholds(false).build()
).build().apply {
        io.github.pedrubik2000.kumapie.torrent.TorrentEngine.tie(this, owner)
        PlayedAudio.now.clear()
        addAnalyticsListener(AudioJump(::seekTo))
        addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = PlayedAudio.now.clear()
        })
        if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger())
        if (lang != null) {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setPreferredAudioLanguage(lang).build()
            addListener(SpokenAudio(this, lang, context))
        }
    }
}

const val BUFFER_BYTES = 48 shl 20

class SpokenAudio(private val player: ExoPlayer, lang: String, private val context: Context? = null) : Player.Listener {
    private val names = NAMES[lang] ?: listOf(lang)

    private fun spoken(f: Format) = f.language?.lowercase()?.let { l -> names.any { l == it || l.startsWith("$it-") } } == true ||
        f.label?.lowercase()?.let { label -> names.any { Regex("(^|[^a-z])$it").containsMatchIn(label) } } == true

    override fun onTracksChanged(tracks: Tracks) {
        val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
        if (audio.size < 2 || audio.any { it.isSelected && spoken(it.getTrackFormat(0)) }) return
        if (audio.any { it.mediaTrackGroup in player.trackSelectionParameters.overrides }) return
        val spokenOnes = audio.filter { spoken(it.getTrackFormat(0)) }
        val want = spokenOnes.firstOrNull { it.isTrackSupported(0) } ?: run {
            spokenOnes.firstOrNull()?.getTrackFormat(0)?.let { f ->
                android.util.Log.w("kumapie", "audio: '${f.label}' (${f.sampleMimeType}) can't play here")
                context?.let { android.widget.Toast.makeText(it, io.github.pedrubik2000.kumapie.i18n.tr(
                    "Its spoken audio (%1\$s) can't play on this device: choose another source", f.label ?: f.sampleMimeType), android.widget.Toast.LENGTH_LONG).show() }
            }
            return
        }
        android.util.Log.i("kumapie", "audio: ${want.getTrackFormat(0).let { "'${it.label}' (${it.language})" }} by its name")
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(want.mediaTrackGroup, 0)).build()
    }

    private companion object {
        val NAMES = mapOf(
            "ja" to listOf("ja", "jp", "jpn", "jap", "japanese", "日本"),
            "de" to listOf("de", "ger", "deu", "german", "deutsch"),
            "en" to listOf("en", "eng", "english"),
        )
    }
}
