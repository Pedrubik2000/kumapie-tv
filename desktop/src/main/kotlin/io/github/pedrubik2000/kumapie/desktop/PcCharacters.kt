package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.lang.ImageDownload
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import io.github.pedrubik2000.kumapie.lang.SeriesCharacterIds
import kumahub.chardict.CharacterDictionaryBuilder
import kumahub.chardict.ImageResizer
import kumahub.chardict.ImageSizes
import kumahub.chardict.ResizedImage
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.concurrent.thread

internal object PcCharacters {
    @Volatile var series = SeriesCharacterIds.ANY
    private val building = ConcurrentHashMap<Int, Thread>()
    private const val WAIT_MS = 25_000L

    val resizer = ImageResizer { bytes ->
        val fail = ResizedImage(bytes, ImageSizes.detectExtension(bytes), 0, 0)
        runCatching {
            val img = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@runCatching fail
            val (w, h) = ImageSizes.fit(img.width, img.height)
            val flat = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            flat.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                color = Color.WHITE
                fillRect(0, 0, w, h)
                drawImage(img.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
                dispose()
            }
            ResizedImage(ByteArrayOutputStream().also { ImageIO.write(flat, "jpg", it) }.toByteArray(), "jpg", w, h)
        }.getOrDefault(fail)
    }

    fun open(settings: Settings, streamId: String): Thread? {
        if (!settings.seriesCharacters) return null
        val kitsu = AniListSync.titleOf(streamId) ?: return null
        val (id, work) = SeriesCharacterIds.workOf(settings, kitsu) ?: return null
        if (PcDicts.yomitan.series.any { SeriesCharacterIds.idOf(it.title) == id }) return null
        return building.computeIfAbsent(id) {
            thread(isDaemon = true, priority = Thread.MIN_PRIORITY) {
                runCatching {
                    val (bytes, r) = SeriesCharacterIds.build(CharacterDictionaryBuilder(ImageDownload::bytes, resizer), id, work)
                    if (r.characters > 0) {
                        val zip = File.createTempFile("series-$id", ".zip").apply { writeBytes(bytes) }
                        runBlocking { PcDicts.yomitan.importSeries(zip) }
                    } else System.err.println("series characters $id: none (${r.error ?: r.failed})")
                }.onFailure { System.err.println("series characters $id: $it") }
                building.remove(id)
            }
        }
    }

    fun prune(settings: Settings) = thread(isDaemon = true, priority = Thread.MIN_PRIORITY) {
        runCatching {
            SeriesCharacterIds.prune(PcDicts.yomitan, settings, io.github.pedrubik2000.kumapie.data.AniListLists.cached(settings.prefs, settings.anilist))
        }
    }

    fun join(settings: Settings, episode: EpisodeDetail, pending: Thread?): EpisodeDetail {
        pending?.join(WAIT_MS)
        val at = SeriesCharacterIds.playing(settings, episode.id).also { series = it }
        val y = PcDicts.yomitan
        val scenes = episode.scenes.map { s -> s.copy(cues = s.cues.map { c ->
            c.copy(segments = JapaneseLookup.joinNames(c.segments) { y.characterName(Lang.JAPANESE, it, at) })
        }) }
        val keys = scenes.flatMap { s -> s.cues.flatMap { c -> c.segments.mapNotNull { it.word } } }.toSet()
        val faces = keys.mapNotNull { k ->
            if (y.characterName(Lang.JAPANESE, k, at) == null) null
            else y.characterPortrait(Lang.JAPANESE, k, episode.work, at)?.let { b ->
                k to org.jetbrains.skia.Image.makeFromEncoded(b).toComposeImageBitmap()
            }
        }.toMap()
        return episode.copy(scenes = scenes, words = episode.words + (keys - episode.words.keys).associateWith { Word("k", "") }, portraits = faces)
    }
}
