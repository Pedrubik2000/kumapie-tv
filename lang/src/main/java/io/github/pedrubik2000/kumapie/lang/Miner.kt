package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.i18n.tr
import android.content.Context
import android.net.Uri
import android.text.TextUtils
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.C
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.LineDef
import io.github.pedrubik2000.kumapie.data.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class Miner(
    private val context: Context,
    private val languages: Languages,
    private val serverNow: () -> String = { "" },
) {
    private val server get() = serverNow()
    private val anki: Cards = Cards.get(context)
    private val dir = File(context.cacheDir, "mining")
    private val lock = Mutex()

    data class Request(
        val episode: EpisodeDetail,
        val scene: Scene,
        val line: Int,
        val word: Word? = null,
        val picture: File? = null,
        val lineAudio: File? = null,
        val strict: Boolean = false,
    )

    data class Word(
        val surface: String,
        val key: String?,
        val lemma: String?,
        val gloss: String,
        val example: Pair<String, String>? = null,
        val definition: LineDef? = null,
        val reading: String? = null,
        val pitch: Int? = null,
        val mono: String? = null,
        val formOf: String? = null,
        val audio: File? = null,
    )

    @Volatile var lastNote: Long = 0

    private var mediaTiming = ""

    suspend fun mine(r: Request, progress: (String) -> Unit): String = mineCard(r, progress).first

    suspend fun mineCard(r: Request, progress: (String) -> Unit): Pair<String, Long> = lock.withLock { withContext(Dispatchers.IO) {
        if (r.episode.lang != "ja") error(tr("Japanese only"))
        mineJapanese(r, languages.japanese, progress)
    } }

    private suspend fun mineJapanese(r: Request, japanese: Japanese, progress: (String) -> Unit): Pair<String, Long> {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val ja = japanese.lang
        val knownJa = japanese.known
        val pkg = knownJa.ankiApp() ?: error(tr("No kuma3 Anki on this device."))
        if (!knownJa.hasPermission(pkg)) error(tr("kumapie may not use Anki yet: allow it in Settings."))
        val (mid, fieldNames) = anki.noteType(pkg, knownJa.noteTypes) ?: anki.addBundledNoteType(pkg, ja)
            ?: error(tr("The Japanese note type isn't in Anki."))
        val slug = slug(r.episode.show)
        val tags = mutableListOf(slug, "kumapie", ja.tag(if (r.word != null) "word" else "sentence"))
        val fields = HashMap<String, String>()
        val w = r.word?.also { x -> x.key?.let(r.scene.meanings::get)?.substringAfter(" = ")?.trim()?.takeIf { it.isNotEmpty() }?.let { fields[SrsCards.SENSE] = it } }
        val reading = w?.let { japaneseWord(fields, it, japanese, pkg) }?.let { (expression, reading) -> reading?.takeIf { w.surface == expression } }
        val tWord = android.os.SystemClock.elapsedRealtime()
        val done = tr("Added to %s", ja.deck) + (w?.let { ": ${it.lemma ?: it.surface}" } ?: "")
        if (r.strict && pkg == SrsCards.PKG) Cards.get(context).srs.existing(ja, fields)?.let { lastNote = it; return tr("Already in your reviews") to it }
        fields += cutScene(r, pkg, fieldNames, "Mined", reading, progress)
        val tScene = android.os.SystemClock.elapsedRealtime()
        w?.formOf?.let { fields["Notes"] = fields["Notes"].orEmpty() + "<br>" + esc("form of $it") }
        val missing = listOf("Sentence", "Sentence Audio", KnownWords.DEF_BI).filter { it !in fieldNames }
        if (missing.isNotEmpty()) error(tr("The Japanese note type has no field %s.", missing.joinToString()))
        lastNote = anki.addNote(pkg, mid, fieldNames.map { fields[it] ?: "" }, tags, anki.deck(pkg, ja.deck))
        val tEnd = android.os.SystemClock.elapsedRealtime()
        Log.i("kumapie", "mine timing: ${w?.surface}: word fields ${tWord - t0} ms, scene ${tScene - tWord} ms ($mediaTiming), add ${tEnd - tScene} ms, total ${tEnd - t0} ms")
        return done to lastNote
    }

    suspend fun sceneFields(r: Request, pkg: String, fieldNames: Collection<String>, how: String, reading: String? = null,
                            progress: (String) -> Unit = {}): HashMap<String, String> =
        lock.withLock { cutScene(r, pkg, fieldNames, how, reading, progress) }

    private suspend fun cutScene(r: Request, pkg: String, fieldNames: Collection<String>, how: String, reading: String? = null,
                                 progress: (String) -> Unit = {}): HashMap<String, String> = withContext(Dispatchers.IO) {
        val japanese = languages.of(r.episode.lang) is Japanese
        val (sentence, cues) = sentence(r.scene, r.line, r.word?.surface)
        val slug = slug(r.episode.show)
        dir.mkdirs()
        val fields = HashMap<String, String>()
        val (startMs, endMs) = lineMs(cues)
        if (pkg == SrsCards.PKG) ownMedia(r, fieldNames, slug, startMs, endMs, progress, fields)
        else {
        progress(tr("Cutting the line's audio…"))
        val lineFile = File(dir, if (opus) "line.ogg" else "line.m4a").apply { delete() }
        cutOnPc(r, startMs, endMs, lineFile) { audioClip(r.episode.video, startMs, endMs, lineFile, r.episode.lang) }
        val line = addAudio(pkg, lineFile, "${slug}_$startMs-$endMs")
        lineFile.delete()
        if ("Video" in fieldNames) {
            progress(tr("Cutting the line…"))
            val clipFile = File(dir, "clip.webm").apply { delete() }
            val start = (r.scene.start * 1000).toLong()
            val end = (r.scene.end * 1000).toLong()
            cutOnPc(r, start, end, clipFile) { clip(r.episode.video, start, end, clipFile, r.episode.lang) }
            fields["Video"] = "[audio:$line][audio:${anki.addMedia(pkg, clipFile, "${slug}_$start-$end")}]"
            clipFile.delete()
        } else {
            fields["Sentence Audio"] = "[audio:$line]"
            (r.picture?.takeIf { it.exists() }
                ?: screenshot(r.episode.video, (startMs + endMs) / 2))?.let {
                fields["Image"] = "<img src=\"${anki.addMedia(pkg, it, "${slug}_$startMs")}\">"
                it.delete()
            }
        }
        }
        progress(tr("Adding to Anki…"))
        val surface = r.word?.surface
        val at = if (japanese && surface != null) sentence.indexOf(surface) else -1
        fields["Sentence"] = if (at < 0) esc(sentence) else esc(sentence.substring(0, at)) + "<b>" + esc(surface!!) +
            (reading?.let { "[${esc(it)}]" } ?: "") + "</b>" + esc(sentence.substring(at + surface.length))
        fields["Notes"] = esc(english(r.scene, cues))
        fields["Context"] = esc("$how in kumapie: ${r.episode.show} · ${r.episode.title}, at ${r.scene.ms / 60_000}:${"%02d".format(r.scene.ms / 1000 % 60)}.")
        fields
    }

    private suspend fun ownMedia(asked: Request, fieldNames: Collection<String>, slug: String, startMs: Long, endMs: Long,
                                 progress: (String) -> Unit, fields: HashMap<String, String>) {
        val pkg = SrsCards.PKG
        val v = asked.episode.video
        val r = if (v.startsWith("/") && !File(v).exists() && server.isNotEmpty()) asked.copy(episode = asked.episode.copy(video = server.trimEnd('/') + v)) else asked
        progress(tr("Cutting the line's audio…"))
        val t0 = android.os.SystemClock.elapsedRealtime()
        val lineFile = File(dir, "line.ogg").apply { delete() }
        val played = r.lineAudio?.takeIf { it.exists() }?.let { wav ->
            runCatching { audioClip(wav.path, 0, C.TIME_END_OF_SOURCE, lineFile, null, CardMedia.AUDIO_BITRATE) }.onFailure { Log.w("kumapie", "played audio: $it") }.isSuccess
        } == true
        runCatching {
            if (!played) cutOnPc(r, startMs, endMs, lineFile) { audioClip(r.episode.video, startMs, endMs, lineFile, r.episode.lang, CardMedia.AUDIO_BITRATE) }
            val name = anki.addMedia(pkg, lineFile, "${slug}_$startMs-$endMs")
            fields[if ("Sentence Audio" in fieldNames) "Sentence Audio" else "Video"] = "[audio:$name]"
        }.onFailure { Log.w("kumapie", "card audio: $it"); lineFile.delete(); if (asked.strict) throw it }
        lineFile.delete()
        val tAudio = android.os.SystemClock.elapsedRealtime()
        val shot = runCatching {
            r.picture?.takeIf { it.exists() } ?: screenshot(r.episode.video, (startMs + endMs) / 2)
        }.onFailure { Log.w("kumapie", "card picture: $it") }.getOrNull()
        if (shot == null) Log.w("kumapie", "card picture: none")
        val small = shot?.let { CardMedia.small(it, File(dir, "card.webp").apply { delete() }) }
        if (small != null && "Image" in fieldNames) fields["Image"] = "<img src=\"${anki.addMedia(pkg, small, "${slug}_$startMs")}\">"
        small?.delete()
        shot?.delete()
        mediaTiming = "audio ${tAudio - t0} ms${if (played) " from played" else ""}, picture ${android.os.SystemClock.elapsedRealtime() - tAudio} ms"
    }

    suspend fun mineText(lang: io.github.pedrubik2000.kumapie.data.Lang, sentence: String, word: Word?, source: String,
                         picture: File? = null): String = lock.withLock { withContext(Dispatchers.IO) {
        val language = languages.of(lang)
        val known = language.known
        val pkg = known.ankiApp() ?: error(tr("No kuma3 Anki on this device."))
        if (!known.hasPermission(pkg)) error(tr("kumapie may not use Anki yet: allow it in Settings."))
        val (mid, fieldNames) = anki.noteType(pkg, known.noteTypes) ?: anki.addBundledNoteType(pkg, lang)
            ?: error(tr("The %s note type isn't in Anki.", lang.displayName))
        val missing = (listOf("Sentence") + if (word != null) listOf(KnownWords.DEF_BI) else emptyList()).filter { it !in fieldNames }
        if (missing.isNotEmpty()) error(tr("The note type has no field %s.", missing.joinToString()))
        dir.mkdirs()
        val fields = HashMap<String, String>()
        var reading: String? = null
        if (word != null) when (language) {
            is Japanese -> reading = japaneseWord(fields, word, language, pkg).let { (expression, r) -> r?.takeIf { word.surface == expression } }
        }
        val surface = word?.surface
        val at = if (language is Japanese && surface != null) sentence.indexOf(surface) else -1
        fields["Sentence"] = if (at < 0) esc(sentence) else esc(sentence.substring(0, at)) + "<b>" + esc(surface!!) +
            (reading?.let { "[${esc(it)}]" } ?: "") + "</b>" + esc(sentence.substring(at + surface.length))
        if (picture != null && "Image" in fieldNames) fields["Image"] = "<img src=\"${anki.addMedia(pkg, picture, "${slug(source)}_${System.currentTimeMillis()}")}\">"
        word?.formOf?.let { fields["Notes"] = esc("form of $it") }
        fields["Context"] = esc("Mined in kumapie: $source.")
        anki.addNote(pkg, mid, fieldNames.map { fields[it] ?: "" }, listOf(slug(source), "kumapie", lang.tag(if (word != null) "word" else "sentence")),
            anki.deck(pkg, lang.deck))
        tr("Added to %s", lang.deck) + (word?.let { ": ${it.lemma ?: it.surface}" } ?: "")
    } }

    suspend fun mineJapaneseWord(w: Word): String = lock.withLock { withContext(Dispatchers.IO) {
        val japanese = languages.japanese
        val pkg = japanese.known.ankiApp() ?: error(tr("No kuma3 Anki on this device."))
        if (!japanese.known.hasPermission(pkg)) error(tr("kumapie may not use Anki yet: allow it in Settings."))
        val (mid, fieldNames) = anki.noteType(pkg, japanese.known.noteTypes) ?: anki.addBundledNoteType(pkg, japanese.lang)
            ?: error(tr("The Japanese note type isn't in Anki."))
        if (KnownWords.DEF_BI !in fieldNames) error(tr("The Japanese note type has no field %s.", KnownWords.DEF_BI))
        dir.mkdirs()
        val fields = HashMap<String, String>()
        japaneseWord(fields, w, japanese, pkg)
        w.formOf?.let { fields["Notes"] = esc("form of $it") }
        fields["Context"] = esc("Mined in kumapie's Japanese dictionary.")
        val ja = japanese.lang
        anki.addNote(pkg, mid, fieldNames.map { fields[it] ?: "" }, listOf("kumapie", ja.tag("word")), anki.deck(pkg, ja.deck))
        tr("Added to %s", ja.deck) + ": ${w.lemma ?: w.surface}"
    } }

    private suspend fun japaneseWord(fields: HashMap<String, String>, w: Word, japanese: Japanese, pkg: String): Pair<String, String?> {
        val expression = w.lemma ?: w.surface
        val kanji = expression.any { it.code in 0x3400..0x9FFF }
        val reading = w.reading?.takeIf { kanji && it.isNotBlank() }
        fields["Word"] = esc(expression) + (reading?.let { "[${esc(it)}]" } ?: "") + (w.pitch?.let { ":$it-" } ?: "")
        fields[KnownWords.DEF_BI] = (CardDefinition.find(japanese.yomitan, expression, w.reading)
            ?: w.formOf?.let { CardDefinition.find(japanese.yomitan, it, null) })?.second ?: esc(w.gloss)
        w.mono?.takeIf { it.isNotBlank() }?.let { fields[KnownWords.DEF_MONO] = esc(it) }
        val recorded = w.audio ?: japanese.audio.recording(expression, w.reading.orEmpty())
        val wav = File(dir, "word.wav").apply { delete() }
        val audio = if (pkg == SrsCards.PKG) null else recorded ?: wav.takeIf { japanese.voice.toFile(expression, it, w.reading) }
        audio?.let { fields["Word Audio"] = "[audio:${addAudio(pkg, it, "kumapie-ja-${expression}")}]" }
        return expression to reading
    }

    @OptIn(UnstableApi::class)
    val opus by lazy { android.os.Build.VERSION.SDK_INT >= 29 && EncoderUtil.getSupportedEncoders(MimeTypes.AUDIO_OPUS).isNotEmpty() }

    suspend fun addAudio(pkg: String, file: File, name: String): String {
        if (pkg == SrsCards.PKG) return ""
        if (file.extension == "ogg" || !opus) return anki.addMedia(pkg, file, name)
        val ogg = File(dir.apply { mkdirs() }, "audio.ogg").apply { delete() }
        return try {
            audioClip(file.path, 0, C.TIME_END_OF_SOURCE, ogg)
            anki.addMedia(pkg, ogg, name)
        } catch (e: Exception) {
            Log.w("kumapie", "opus: $e")
            anki.addMedia(pkg, file, name)
        } finally {
            ogg.delete()
        }
    }

    private suspend fun cutOnPc(r: Request, startMs: Long, endMs: Long, out: File, onDevice: suspend () -> Unit) {
        try {
            onDevice()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException || server.isEmpty() || !r.episode.video.startsWith("http")) throw e
            Log.w("kumapie", "cut on the PC: ${e.cause ?: e}")
            val q = "src=${java.net.URLEncoder.encode(r.episode.video, "UTF-8")}&start=$startMs&end=$endMs&lang=${r.episode.lang}&kind=${out.extension}"
            val conn = URL("${server.trimEnd('/')}/api/tv/cut?$q").openConnection() as HttpURLConnection
            conn.readTimeout = 180_000
            try {
                if (conn.responseCode != 200) throw e
                conn.inputStream.use { i -> out.outputStream().use { i.copyTo(it) } }
            } finally {
                conn.disconnect()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun Transformer.Builder.audioOf(lang: String?): Transformer.Builder = if (lang == null) this else setAssetLoaderFactory(
        DefaultAssetLoaderFactory(context, DefaultDecoderFactory.Builder(context).build(), Clock.DEFAULT, DefaultMediaSourceFactory(context),
            DataSourceBitmapLoader(context)) { c ->
            DefaultTrackSelector(c, DefaultTrackSelector.Parameters.Builder().setConstrainAudioChannelCountToDeviceCapabilities(false)
                .setForceHighestSupportedBitrate(true).setPreferredAudioLanguage(lang).build())
        },
    )

    @OptIn(UnstableApi::class)
    suspend fun audioClip(source: String, startMs: Long, endMs: Long, out: File, lang: String? = null, bitrate: Int = 32_000) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val uri = io.github.pedrubik2000.kumapie.torrent.TorrentEngine.local(source).let { if (it.startsWith("/")) Uri.fromFile(File(it)) else Uri.parse(it) }
            val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
            ).build()
            val ogg = out.extension == "ogg"
            val transformer = Transformer.Builder(context).audioOf(lang)
                .setAudioMimeType(if (ogg) MimeTypes.AUDIO_OPUS else MimeTypes.AUDIO_AAC)
                .apply {
                    if (ogg) setMuxerFactory(OggMuxer.Factory(if (endMs == C.TIME_END_OF_SOURCE) null else (endMs - startMs) * 1000)).setEncoderFactory(DefaultEncoderFactory.Builder(context)
                        .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(bitrate).build()).build())
                }
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, result: ExportResult, e: ExportException) {
                        Log.w("kumapie", "audio clip: $e")
                        if (cont.isActive) cont.resumeWithException(IllegalStateException(tr("Couldn't cut the line's audio: %s", e.errorCodeName), e))
                    }
                })
                .build()
            val resample = if (ogg) listOf(SonicAudioProcessor().apply { setOutputSampleRateHz(48_000) }) else listOf()
            transformer.start(EditedMediaItem.Builder(item).setRemoveVideo(true).setEffects(Effects(resample, listOf())).build(), out.path)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }

    private fun screenshot(source: String, ms: Long): File? = runCatching {
        val out = File(dir, "shot.webp").apply { delete() }
        android.media.MediaMetadataRetriever().use { r ->
            val local = io.github.pedrubik2000.kumapie.torrent.TorrentEngine.local(source); when {
                local.startsWith("/") -> r.setDataSource(local)
                local.startsWith("http") -> r.setDataSource(local, HashMap())
                else -> r.setDataSource(context, Uri.parse(local))
            }
            val sync = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            val frame = (if (android.os.Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(ms * 1000, sync, 854, 480)
                else r.getFrameAtTime(ms * 1000, sync)) ?: return@use null
            @Suppress("DEPRECATION")
            val webp = if (android.os.Build.VERSION.SDK_INT >= 30) android.graphics.Bitmap.CompressFormat.WEBP_LOSSY else android.graphics.Bitmap.CompressFormat.WEBP
            out.outputStream().use { frame.compress(webp, 80, it) }
            out
        }
    }.onFailure { Log.w("kumapie", "screenshot: $it") }.getOrNull()

    @OptIn(UnstableApi::class)
    suspend fun clip(source: String, startMs: Long, endMs: Long, out: File, lang: String? = null) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val uri = io.github.pedrubik2000.kumapie.torrent.TorrentEngine.local(source).let { if (it.startsWith("/")) Uri.fromFile(File(it)) else Uri.parse(it) }
            val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
            ).build()
            val edited = EditedMediaItem.Builder(item)
                .setEffects(Effects(listOf(), listOf(Presentation.createForHeight(480))))
                .build()
            val transformer = Transformer.Builder(context).audioOf(lang)
                .setMuxerFactory(WebmMuxer.Factory())
                .setVideoMimeType(if (EncoderUtil.getSupportedEncoders(MimeTypes.VIDEO_VP9).isNotEmpty()) MimeTypes.VIDEO_VP9 else MimeTypes.VIDEO_VP8)
                .setAudioMimeType(MimeTypes.AUDIO_OPUS)
                .setEncoderFactory(DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(280_000).setiFrameIntervalSeconds(10f).build())
                    .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(64_000).build()).build())
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, result: ExportResult, e: ExportException) {
                        Log.w("kumapie", "clip: $e")
                        if (cont.isActive) cont.resumeWithException(IllegalStateException(tr("Couldn't cut the line: %s", e.errorCodeName), e))
                    }
                })
                .build()
            transformer.start(edited, out.path)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }

    suspend fun recontext(notes: List<Long>, r: Request): Int = withContext(Dispatchers.IO) {
        if (r.episode.lang != "ja") return@withContext 0
        val language = languages.of(r.episode.lang)
        val pkg = SrsCards.PKG
        val japanese = language is Japanese
        val text = plain(sentence(r.scene, r.line, r.word?.surface).first)
        val stale = anki.notes(pkg, "nid:" + notes.joinToString(",")).filter { plain(it.fields["Sentence"].orEmpty()) != text }
        if (stale.isEmpty()) return@withContext 0
        val names = anki.noteType(pkg, language.known.noteTypes)?.second ?: stale.first().fields.keys
        val scene = sceneFields(r, pkg, names, "Rated")
        val own = Cards.get(context).srs
        val old = stale.flatMap { CardMedia.names(it.fields.values).toList() }.filterNotNull().toSet()
        for (n in stale) {
            val fields = HashMap(scene)
            Regex("<br>form of .*$").find(n.fields["Notes"].orEmpty())?.let { fields["Notes"] = scene["Notes"].orEmpty() + it.value }
            own.update(n.id, fields, null)
        }
        val used = anki.notes(pkg, "deck:${language.lang.deck}").flatMap { CardMedia.names(it.fields.values).toList() }.filterNotNull().toSet()
        CardMedia.sweep(context, old, used)
        Log.i("kumapie", "recontext: ${stale.size} of ${notes.size} notes now at ${r.episode.title} scene ${r.scene.index + 1}")
        stale.size
    }

    private fun plain(field: String) = android.text.Html.fromHtml(field, 0).toString()
        .replace(Regex("""\[[^\]]*]"""), "").replace(Regex("""\s+"""), "")

    fun english(scene: Scene, cues: List<Cue>): String {
        val start = cues.first().start
        val end = cues.last().end
        val overlapping = scene.english.filter { it.end > start + 0.1 && it.start < end - 0.1 }
        return (overlapping.ifEmpty { scene.english }).joinToString(" ") { it.text }
    }

    private fun esc(s: String) = TextUtils.htmlEncode(s)

    fun slug(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')

    companion object {
        fun sentence(scene: Scene, line: Int, surface: String? = null): Pair<String, List<Cue>> {
            val text = scene.cues[line].text.trim()
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val own = surface?.takeIf { lines.size > 1 }?.let { s -> lines.firstOrNull { s in it } }
            return (own ?: text) to listOf(scene.cues[line])
        }

        fun lineMs(cues: List<Cue>): Pair<Long, Long> =
            ((cues.first().start - 0.25).coerceAtLeast(0.0) * 1000).toLong() to ((cues.last().end + 0.25) * 1000).toLong()
    }
}
