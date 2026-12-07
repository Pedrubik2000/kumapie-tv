package io.github.pedrubik2000.kumapie.mobile.local

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaCodec
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExoPlayerAssetLoader
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.JitenSplitter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

var Settings.sonioxKey: String
    get() = prefs.getString("soniox_key", "") ?: ""
    set(value) = prefs.edit().putString("soniox_key", value.trim()).apply()

var Settings.videoHeight: Int
    get() = prefs.getInt("video_height", 720)
    set(value) = prefs.edit().putInt("video_height", value).apply()

var Settings.englishSource: String
    get() = (prefs.getString("english_source", "device") ?: "device").let { if (it == "gemma") "device" else it }
    set(value) = prefs.edit().putString("english_source", value).apply()

class ProcessWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val local = LocalEpisodes(context)
    private val settings = Settings(context)
    private var height = 720
    private var lang = Lang.JAPANESE
    private var transcriber = "soniox"
    private var english = "device"
    private var shown: String? = null
    private var type: String? = null
    private var match: String? = null

    override suspend fun doWork(): Result {
        val url = inputData.getString(URL) ?: return Result.failure()
        val show = inputData.getString(SHOW)?.takeIf { it.isNotBlank() }
        type = inputData.getString(TYPE)
        match = inputData.getString(MATCH)
        height = inputData.getInt(HEIGHT, 720)
        lang = Lang.JAPANESE
        transcriber = inputData.getString(TRANSCRIBER) ?: settings.transcriber
        english = inputData.getString(ENGLISH) ?: settings.englishSource
        val id = idFor(url)
        runCatching { setForeground(foreground(tr("Starting…"), 0f)) }
        return try {
            if (inputData.getString(LANG) != "ja") error(tr("Japanese only"))
            Result.success(workDataOf(STAGE to withContext(Dispatchers.IO) { process(id, url, show) }, SHOWN to shown))
        } catch (e: Throwable) {
            Log.w("kumapie", "process $url: $e")
            if (offline(e) && runAttemptCount < 10) return Result.retry()
            val why = e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.toString()
            val again = inputData.keyValueMap.filterKeys { !it.startsWith(AGAIN) }.mapKeys { AGAIN + it.key }
            Result.success(Data.Builder().putAll(again).putString(STAGE, "Failed: $why").putString(SHOWN, tr("Failed: %s", why)).build())
        }
    }

    private suspend fun process(id: String, url: String, showName: String?): String {
        if (inputData.getBoolean(PC, false)) return toPc(url, showName)
        val listKind = inputData.getString(KIND)
        if (listKind != null && !inputData.getBoolean(PART, false)) {
            report(tr("Asking YouTube…"), 0.02f)
            if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
            val qjs = File(applicationContext.applicationInfo.nativeLibraryDir, "libqjs.so").path
            val urls = JSONArray(Python.getInstance().getModule("youtube").callAttr("listing", url, listKind, inputData.getInt(COUNT, 10), qjs).toString())
            for (i in 0 until urls.length()) enqueue(applicationContext, urls.getString(i), showName, height, lang, transcriber, english, part = true, type = type, match = match,
                label = "YouTube ${i + 1}/${urls.length()}: ${urls.getString(i).substringAfterLast('/')}")
            return "YouTube: ${urls.length()} video(s) queued".also { shown = tr("YouTube: %d video(s) queued", urls.length()) }
        }
        if (local.json(id).exists()) return (local.entries().firstOrNull { it.id == id }?.title ?: url).let { shown = tr("Already here: %s", it); "Already here: $it" }
        val youtube = viaYtDlp(url)
        val file = url.startsWith("content:")
        val rdToken = if (youtube || file) "" else settings.rdToken.ifBlank { error(tr("Add your Real-Debrid token in Settings first.")) }
        if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
        val py = Python.getInstance()
        val logger = Logger()
        val rd = py.getModule("realdebrid")

        if (!youtube && !file && !inputData.getBoolean(PART, false)) {
            report(tr("Asking Real-Debrid…"), 0.02f)
            val files = JSONArray(ticking(0.02f) { rd.callAttr("episodes", rdToken, url, logger).toString() })
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val about = JSONObject(rd.callAttr("describe", f.getString("name"), f.getBoolean("single")).toString())
                enqueue(applicationContext, f.getString("link"), showName ?: about.getString("show").takeIf { lang != Lang.JAPANESE }, height, lang, transcriber, english, part = true, type = type, match = match,
                    label = f.getString("name"))
            }
            return "Real-Debrid: ${files.length()} episode(s) queued".also { shown = tr("Real-Debrid: %d episode(s) queued", files.length()) }
        }

        val japanese = lang == Lang.JAPANESE
        val jimakuKey = if (japanese && !youtube) settings.jimakuKey.ifBlank { error(tr("Add your Jimaku API key in Settings first.")) } else ""
        val parakeetJa = Parakeet(applicationContext, japanese = true)
        if (japanese && youtube && !parakeetJa.isReady) error(tr("Download the Japanese speech model (Parakeet) in Settings first."))
        if (japanese && !JapaneseModel(applicationContext).isReady) error(tr("Download the Japanese words dictionary in Settings first."))
        val parakeetHere = !japanese && transcriber == "parakeet"
        val key by lazy { if (parakeetHere || japanese) "" else settings.sonioxKey.ifBlank { error(tr("Add your Soniox key in Settings first.")) } }
        fun needSpeechModel() { if (parakeetHere && !Parakeet(applicationContext).isReady) error(tr("Download the speech model (Parakeet) in Settings first.")) }
        if (!youtube) { key; needSpeechModel() }
        val dir = local.dir(id).apply { mkdirs() }
        val dl = File(dir, "download").apply { mkdirs() }
        val embedded = File(dir, "embedded").apply { mkdirs() }
        fun inside(code: String) = embedded.listFiles()?.firstOrNull { it.name.startsWith("embedded.$code.") }

        val video = local.video(id)
        val audio = File(dir, "audio.m4a")
        val title: String
        var show: String
        var anilistId: Int? = null
        var sourceName = ""
        var season: Int? = null
        var number: Int? = null
        if (youtube) {
            report(tr("Downloading…"), 0.02f)
            val qjs = File(applicationContext.applicationInfo.nativeLibraryDir, "libqjs.so").path
            val got = JSONObject(ticking(0.02f) { py.getModule("youtube").callAttr("download", url, dl.path, qjs, logger, height,
                listOf(lang.code, lang.translation).distinct().joinToString(",")).toString() })
            got.optJSONObject("subs")?.let { subs ->
                for (code in subs.keys()) File(subs.getString(code)).let { f -> f.copyTo(File(embedded, "embedded.$code.${f.extension}"), overwrite = true) }
            }
            title = got.getString("title")
            show = showName ?: got.optString("channel").ifBlank { "YouTube" }
            report(tr("Putting the video together…"), 0.35f)
            val audioPart = got.optString("audio").takeIf { it.isNotBlank() && it != "null" }
            if (audioPart != null) {
                mux(got.getString("video"), audioPart, video)
                File(audioPart).copyTo(audio, overwrite = true)
            } else {
                File(got.getString("video")).copyTo(video, overwrite = true)
                extractAudio(video, audio)
            }
        } else {
            val kept = File(dir, "source.txt")
            val converted = local.thumb(id).exists() && kept.exists()
            val source = if (file) Uri.parse(url) else if (converted) null else {
                report(tr("Downloading…"), 0.02f)
                Uri.fromFile(File(ticking(0.02f) { rd.callAttr("download", rdToken, url, dl.path, logger).toString() }))
            }
            val name = if (converted) kept.readText() else if (file) displayName(source!!) else source!!.lastPathSegment ?: "video"
            if (!converted) kept.writeText(name)
            sourceName = name
            val about = JSONObject(rd.callAttr("describe", name, file).toString())
            title = about.getString("title")
            show = showName ?: about.getString("show")
            season = about.optInt("season").takeIf { !about.isNull("season") }
            number = about.optInt("number").takeIf { !about.isNull("number") }
            val mkv = source?.takeIf { it.scheme == "file" }?.path?.takeIf { it.endsWith(".mkv", ignoreCase = true) }
            if (mkv != null && embedded.list().isNullOrEmpty()) {
                report(tr("Reading the subtitles inside the video…"), 0.3f)
                for (code in setOf(lang.code, "en", lang.translation)) py.getModule("mkvsubs").callAttr("extract", mkv, code, embedded.path)
            }
            if (!converted) {
                report(tr("Converting the video (%s audio)…", lang.displayName), 0.35f)
                remux(source!!, video)
            }
            if (!converted || !audio.exists()) extractAudio(video, audio)
        }
        thumbnail(video, local.thumb(id))
        val duration = durationOf(video)

        val soniox = english == "soniox" && !parakeetHere && !japanese
        var sonioxEnglish = JSONArray()
        var synced = ""
        val cues = if (!japanese && inside(lang.code) != null) {
            synced = tr("from the video")
            py.getModule("jimaku").callAttr("cues", inside(lang.code)!!.path, lang.code).toString()
        } else if (japanese && inside("ja") != null) {
            synced = tr("inside the video")
            py.getModule("jimaku").callAttr("cues", inside("ja")!!.path, "ja").toString()
        } else if (japanese && youtube) {
            val kept = File(dir, "cues.json")
            if (!kept.exists()) kept.writeText(parakeetJa.cuesJa(audio) { report(it, 0.55f) })
            kept.readText()
        } else if (japanese) {
            report(tr("Finding Japanese subtitles on Jimaku…"), 0.45f)
            val jm = py.getModule("jimaku")
            val found = JSONObject(jm.callAttr("candidates", jimakuKey, show, season, number, sourceName).toString())
            if (showName == null) found.optJSONObject("anilist")?.optString("romaji")?.takeIf { it.isNotBlank() }?.let { show = it }
            anilistId = found.optJSONObject("anilist")?.optInt("id")?.takeIf { it > 0 }
            val files = found.getJSONArray("files")
            if (files.length() == 0) error(tr("No Japanese subtitles on Jimaku for %s", show) + (number?.let { tr(" episode %d", it) } ?: ""))
            val pick = files.getJSONObject(0)
            val raw = File(jm.callAttr("download", jimakuKey, pick.getString("url"), pick.getString("name"), number, dl.path).toString())
            report(tr("Fitting the subtitles to the audio…"), 0.55f)
            val fitted = File(dir, "subtitles." + raw.extension.lowercase())
            val reference = inside("en")?.let { JSONArray(py.getModule("jimaku").callAttr("cues", it.path, "en").toString()) }
            val sub = SubSync(applicationContext)
            synced = sub.sync(audio, raw, fitted, reference)
            val fittedCues = jm.callAttr("cues", fitted.path).toString()
            val check = JSONArray(fittedCues).let { c -> SyncCheck.check((0 until c.length()).map { c.getJSONArray(it) }.filter { !it.getString(2).startsWith("♪") }.map { it.getDouble(0) to it.getDouble(1) }, sub.reference, sub.speech) }
            synced += when {
                check.ok -> tr(" · in sync")
                kotlin.math.abs(check.shift) > SyncCheck.LIMIT -> tr(" · check the timing: try %s in the player's Subtitle timing", "%+.1f s".format(java.util.Locale.ROOT, check.shift))
                else -> tr(" · check the timing at %s", SyncCheck.parts(check.off))
            }
            File(dir, "subtitles.txt").writeText("${pick.getString("name")}\nsynced: $synced\n" +
                "check (${if (sub.speech) "speech" else "English"}): whole ${"%+.1f".format(java.util.Locale.ROOT, check.shift)} s\n${check.details}")
            File(dir, "sync-reference.tsv").writeText(sub.reference.joinToString("") { "${it.first}\t${it.second}\n" })
            fittedCues
        } else {
            val kept = File(dir, "transcript.json")
            if (!kept.exists()) { key; needSpeechModel() }
            val transcript = if (kept.exists()) kept.readText() else if (parakeetHere) {
                Parakeet(applicationContext).transcribe(audio) { report(it, 0.55f) }
            } else {
                report(tr("Transcribing with Soniox…"), 0.45f)
                py.getModule("newepisode").callAttr("transcribe", audio.path, key, lang.code, if (soniox && lang.code != lang.translation) lang.translation else "", logger).toString()
            }
            kept.writeText(transcript)
            sonioxEnglish = JSONObject(transcript).getJSONArray("english")
            py.getModule("newepisode").callAttr("cues", transcript).toString()
        }

        val englishFile = inside(lang.translation)?.takeIf { lang.code != lang.translation }
        val englishCues = when {
            englishFile != null -> py.getModule("jimaku").callAttr("cues", englishFile.path, lang.translation).toString()
            soniox && sonioxEnglish.length() > 0 -> sonioxEnglish.toString()
            english == "none" || lang.code == lang.translation -> "[]"
            else -> {
                report(tr("Translating to %s on the device…", lang.translationDisplayName), 0.75f)
                translate(JSONArray(cues))
            }
        }

        report(tr("Finding the words…"), 0.9f)
        val jaModel = JapaneseModel(applicationContext)
        val jiten = japanese && jaModel.splitterReady
        val parsed = if (!japanese) "" else {
            val texts = JSONArray(cues).let { a -> (0 until a.length()).map { a.getJSONArray(it).getString(2) } }
            JSONArray(jaModel.words(texts).map { tokens ->
                JSONArray(tokens.map { t -> JSONArray().put(t.surface).put(t.begin).put(if (t.isWord) t.base else JSONObject.NULL).put(JSONObject.NULL) })
            }).toString()
        }
        val episode = py.getModule("newepisode").callAttr("build", id, show, title, duration,
            video.path, cues, englishCues, lang.code, parsed).toString()
            .let { if (jiten) JSONObject(it).put("splitter", JitenSplitter.ID).toString() else it }
        local.json(id).writeText(episode)
        audio.delete()
        dl.deleteRecursively()
        val kind = type?.takeIf { !viaYtDlp(url) } ?: LocalEpisodes.category(url, lang.code, number)
        local.add(LocalEpisodes.Entry(id, show, title, duration, url, season, number, lang = lang.code, kind = kind))
        (match ?: anilistId?.let { "anilist:$it" } ?: "youtube:$url".takeIf { isYouTube(url) })
            ?.takeIf { local.meta(local.showId(show)) == null }?.let { m ->
            runCatching {
                ShowMeta(applicationContext).apply(local.showId(show), kind, m.substringBefore(':'), m.substringAfter(':'),
                    listOf(Lang.speaker, lang.code, "en"))
            }.onFailure { Log.w(TAG, "show metadata: $it") }
        }
        val done = "Done: $title" + (if (synced.isNotEmpty()) " (subtitles $synced)" else "") +
            (if (englishFile != null) " (English from the video)" else "")
        shown = tr("Done: %s", title) + (if (synced.isNotEmpty()) tr(" (subtitles %s)", synced) else "") +
            (if (englishFile != null) tr(" (English from the video)") else "")
        report(shown!!, 1f)
        SyncWorker.now(applicationContext)
        return done
    }

    private suspend fun toPc(url: String, showName: String?): String {
        val api = io.github.pedrubik2000.kumapie.data.Api(settings.server, settings.owner)
        if (settings.server.isBlank() || settings.owner.isBlank()) error(tr("Making it on the PC needs Settings > server and whose device it is."))
        val job = JSONObject().put("show", showName ?: "").put("type", type ?: "").put("height", height)
            .put("kind", inputData.getString(KIND) ?: if (isYouTube(url)) "video" else JSONObject.NULL)
            .put("count", inputData.getInt(COUNT, 10)).put("rd", settings.rdToken).put("jimaku", settings.jimakuKey)
        val what = if (url.startsWith("content:")) {
            val uri = Uri.parse(url)
            val name = displayName(uri)
            val size = applicationContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L } ?: -1L
            if (size <= 0) error(tr("Can't read %s", name))
            val input = applicationContext.contentResolver.openInputStream(uri) ?: error(tr("Can't read %s", name))
            job.put("upload", api.upload(idFor(url).removePrefix("local-"), name, size, input) {
                report(tr("Sending to the PC: %d%%", (it * 100).toInt()), it)
            })
            name
        } else {
            job.put("url", url)
            url
        }
        report(tr("Sending to the PC…"), 1f)
        api.makeOnPc(lang.code, job)
        Subscriptions(applicationContext).markSent(idFor(url))
        shown = tr("Sent to the PC as %s", tr(lang.name))
        return "Sent to the PC: $what"
    }

    private suspend fun <T> ticking(progress: Float, block: () -> T): T = coroutineScope {
        val ticker = launch { while (true) { delay(1000); if (lastLine.isNotEmpty()) report(lastLine, progress) } }
        try { block() } finally { ticker.cancel(); lastLine = "" }
    }

    private fun displayName(uri: Uri): String = applicationContext.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: "video"

    @OptIn(UnstableApi::class)
    private suspend fun remux(source: Uri, out: File) = withContext(Dispatchers.Main) {
        val heavy = withContext(Dispatchers.IO) { bitsPerSecond(source) > 15_000_000 }
        if (heavy) report(tr("Converting the video (%s audio, re-encoding a large video)…", lang.displayName), 0.35f)
        suspendCancellableCoroutine { cont ->
            val ctx = applicationContext
            val german = DefaultTrackSelector.Parameters.Builder(ctx).setPreferredAudioLanguage(lang.code)
                .setForceHighestSupportedBitrate(true).setConstrainAudioChannelCountToDeviceCapabilities(false).build()
            val loader = ExoPlayerAssetLoader.Factory(ctx, DefaultDecoderFactory(ctx), Clock.DEFAULT, DefaultMediaSourceFactory(ctx),
                { c -> DefaultTrackSelector(c).apply { setParameters(german) } }, null, DefaultLoadControl())
            val builder = Transformer.Builder(ctx)
                .setAssetLoaderFactory(loader)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
            if (heavy) builder.setVideoMimeType(MimeTypes.VIDEO_H265).setEncoderFactory(
                androidx.media3.transformer.DefaultEncoderFactory.Builder(ctx).setRequestedVideoEncoderSettings(
                    androidx.media3.transformer.VideoEncoderSettings.Builder().setBitrate(5_000_000).build()).build())
            val transformer = builder
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, result: ExportResult, e: ExportException) {
                        Log.w("kumapie", "remux: $e")
                        if (cont.isActive) cont.resumeWithException(IllegalStateException(tr("Couldn't convert the video: %s", e.errorCodeName), e))
                    }
                })
                .build()
            transformer.start(EditedMediaItem.Builder(MediaItem.fromUri(source)).build(), out.path)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }

    private fun bitsPerSecond(source: Uri): Long = runCatching {
        val bytes = applicationContext.contentResolver.openFileDescriptor(source, "r")?.use { it.statSize } ?: return 0
        val ms = MediaMetadataRetriever().use { r ->
            r.setDataSource(applicationContext, source)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
        } ?: return 0
        if (ms <= 0) 0 else bytes * 8 * 1000 / ms
    }.getOrDefault(0)

    private suspend fun translate(cues: JSONArray): String = withTranslator { translator ->
        val out = JSONArray()
        for (i in 0 until cues.length()) {
            val c = cues.getJSONArray(i)
            out.put(JSONArray().put(c.getDouble(0)).put(c.getDouble(1)).put(translator.translate(c.getString(2)).await()))
            if (i % 20 == 0) report(tr("Translating to %1\$s: %2\$d%%", lang.translationDisplayName, i * 100 / cues.length()), 0.75f + 0.15f * i / cues.length())
        }
        out.toString()
    }

    private suspend fun <T> withTranslator(use: suspend (com.google.mlkit.nl.translate.Translator) -> T): T {
        val translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.fromLanguageTag(lang.code)!!).setTargetLanguage(TranslateLanguage.fromLanguageTag(lang.translation)!!).build())
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            return use(translator)
        } finally {
            translator.close()
        }
    }

    private fun mux(videoPath: String, audioPath: String, out: File) {
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val sources = listOf(videoPath, audioPath).map { path ->
            MediaExtractor().apply { setDataSource(path) }.let { ex ->
                val track = (0 until ex.trackCount).first { t ->
                    val mime = ex.getTrackFormat(t).getString(MediaFormat.KEY_MIME) ?: ""
                    if (path == videoPath) mime.startsWith("video/") else mime.startsWith("audio/")
                }
                ex.selectTrack(track)
                Triple(ex, muxer.addTrack(ex.getTrackFormat(track)), track)
            }
        }
        muxer.start()
        val buf = ByteBuffer.allocate(4 shl 20)
        val info = MediaCodec.BufferInfo()
        for ((ex, track, _) in sources) {
            while (true) {
                val size = ex.readSampleData(buf, 0)
                if (size < 0) break
                info.set(0, size, ex.sampleTime, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(track, buf, info)
                ex.advance()
            }
            ex.release()
        }
        muxer.stop()
        muxer.release()
    }

    private fun extractAudio(video: File, out: File) {
        val ex = MediaExtractor().apply { setDataSource(video.path) }
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ex.selectTrack(track)
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val t = muxer.addTrack(ex.getTrackFormat(track))
        muxer.start()
        val buf = ByteBuffer.allocate(1 shl 20)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val size = ex.readSampleData(buf, 0)
            if (size < 0) break
            info.set(0, size, ex.sampleTime, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer.writeSampleData(t, buf, info)
            ex.advance()
        }
        muxer.stop(); muxer.release(); ex.release()
    }

    private fun thumbnail(video: File, out: File) = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(video.path)
            r.getFrameAtTime(15_000_000)?.let { bmp -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
        }
    }

    private fun durationOf(video: File): Double = runCatching {
        MediaMetadataRetriever().use { r -> r.setDataSource(video.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble() / 1000 }
    }.getOrDefault(0.0)

    inner class Logger {
        fun log(line: String) {
            Log.i("kumapie", "process: $line")
            lastLine = line
        }
    }

    @Volatile private var lastLine = ""
    private var lastReport = 0L

    private suspend fun report(stage: String, progress: Float) {
        val now = System.currentTimeMillis()
        if (now - lastReport < 500 && progress < 1f) return
        lastReport = now
        setProgress(workDataOf(STAGE to stage, PROGRESS to progress))
        runCatching { setForeground(foreground(stage, progress)) }
    }

    private fun foreground(stage: String, progress: Float): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Downloads"), NotificationManager.IMPORTANCE_LOW))
        }
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(tr("New episode"))
            .setContentText(stage)
            .setProgress(100, (progress * 100).toInt(), false)
            .setOngoing(true).setSilent(true).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(997, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(997, n)
    }

    companion object {
        const val URL = "url"
        private const val AGAIN = "again."
        const val SHOW = "show"
        const val HEIGHT = "height"
        const val LANG = "lang"
        const val TRANSCRIBER = "transcriber"
        const val KIND = "kind"
        const val TYPE = "type"
        const val MATCH = "match"
        const val COUNT = "count"
        const val ENGLISH = "english"
        const val PART = "part"
        const val PC = "pc"
        const val STAGE = "stage"
        const val SHOWN = "shown"
        const val PROGRESS = "progress"
        const val LABEL = "label"
        const val ERROR = "error"
        private const val CHANNEL = "downloads"
        private const val TAG = "process"
        private const val QUEUE = "process-queue"

        fun isYouTube(url: String) = Regex("""^https?://([\w-]+\.)?(youtube\.com|youtu\.be)/""").containsMatchIn(url)
        fun isTikTok(url: String) = Regex("""^https?://([\w-]+\.)?tiktok\.com/""").containsMatchIn(url)
        fun viaYtDlp(url: String) = isYouTube(url) || isTikTok(url)

        fun idFor(url: String): String {
            val video = Regex("""(?:youtu\.be/|[?&]v=|/shorts/|/live/|/embed/)([\w-]{11})""").find(url)?.groupValues?.get(1)?.let { "youtube:$it" }
                ?: Regex("""tiktok\.com/.*?/video/(\d+)""").find(url)?.groupValues?.get(1)?.let { "tiktok:$it" }
            return "local-" + MessageDigest.getInstance("SHA-1").digest((video ?: url.trim()).toByteArray())
                .joinToString("") { "%02x".format(it) }.take(12)
        }

        fun start(context: Context, url: String, show: String?, height: Int, lang: Lang, transcriber: String, english: String,
                  kind: String? = null, count: Int = 10, type: String? = null, match: String? = null, pc: Boolean = false) =
            enqueue(context, url.trim(), show, height, lang, transcriber, english, part = false, kind = kind, count = count,
                type = type, match = match, pc = pc)

        private fun enqueue(context: Context, url: String, show: String?, height: Int, lang: Lang, transcriber: String,
                            english: String, part: Boolean, kind: String? = null, count: Int = 10, label: String? = null,
                            type: String? = null, match: String? = null, pc: Boolean = false) {
            val offline = !pc && url.startsWith("content:") && transcriber == "parakeet" && lang != Lang.JAPANESE && english != "soniox"
            val req = OneTimeWorkRequestBuilder<ProcessWorker>()
                .setInputData(workDataOf(URL to url, SHOW to show, HEIGHT to height, LANG to lang.code, TRANSCRIBER to transcriber,
                    ENGLISH to english, PART to part, KIND to kind, COUNT to count, LABEL to (label ?: url), TYPE to type, MATCH to match,
                    PC to pc))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (offline) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED).build())
                .addTag(TAG).addTag("label:" + (label ?: url).take(120)).addTag("id:" + idFor(url)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(QUEUE, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
        }

        private fun offline(e: Throwable) = generateSequence(e) { it.cause }.any {
            it is java.net.UnknownHostException || it is java.net.ConnectException ||
                listOf("No address associated with hostname", "Network is unreachable", "download cut off").any { m -> it.message?.contains(m) == true }
        }

        fun states(context: Context): Flow<List<String>> = WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).map { infos ->
            infos.filter { it.state != WorkInfo.State.CANCELLED }.sortedBy { it.state.isFinished }.map { info ->
                when (info.state) {
                    WorkInfo.State.RUNNING -> info.progress.getString(STAGE) ?: "Working…"
                    WorkInfo.State.ENQUEUED -> "Waiting for a connection…"
                    WorkInfo.State.BLOCKED -> "Queued"
                    WorkInfo.State.FAILED -> "Failed: " + (info.outputData.getString(ERROR) ?: "unknown error")
                    WorkInfo.State.SUCCEEDED -> info.outputData.getString(STAGE) ?: "Done"
                    else -> ""
                }
            }.filter { it.isNotEmpty() }
        }
    }
}

internal suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
