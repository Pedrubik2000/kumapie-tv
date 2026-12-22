package io.github.pedrubik2000.kumapie.player

import android.os.SystemClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SKIP_BOTH
import io.github.pedrubik2000.kumapie.data.SKIP_OFF
import io.github.pedrubik2000.kumapie.data.Subtitles
import io.github.pedrubik2000.kumapie.data.Word
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class SceneController(
    val episode: EpisodeDetail,
    private val player: Player,
    val settings: Settings,
    private val api: Backend,
    private val reversibleTiming: Boolean = false,
) {
    var scenes by mutableStateOf(episode.scenes)
        private set
    val lang: Lang = Lang.of(episode.lang)

    val words: SnapshotStateMap<String, Word> = mutableStateMapOf<String, Word>().apply { putAll(episode.words) }

    var index by mutableIntStateOf(startIndex())
        private set
    val scene: Scene get() = scenes[index]
    var position by mutableDoubleStateOf(scenes.firstOrNull()?.start ?: 0.0)
        private set
    var playing by mutableStateOf(false)
        private set
    var atSceneEnd by mutableStateOf(false)
        private set

    var pauseAtSceneEnd by mutableStateOf(settings.pauseAtSceneEnd)
        private set
    var pauseAtSceneStart by mutableStateOf(settings.pauseAtSceneStart)
        private set
    var playThroughKnown by mutableStateOf(settings.playThroughKnown)
        private set
    var plainWords by mutableStateOf(settings.plainWords)
        private set
    var slow by mutableStateOf(settings.slow)
        private set
    var subtitles by mutableStateOf(settings.subtitles)
    val showTarget: Boolean get() = subtitles != Subtitles.ENGLISH
    val blurTarget: Boolean get() = subtitles == Subtitles.BLURRED || subtitles == Subtitles.BOTH_BLURRED
    val showEnglish: Boolean get() = subtitles == Subtitles.ENGLISH || subtitles == Subtitles.BOTH_BLURRED || subtitles == Subtitles.BOTH || subtitles == Subtitles.BOTH_HIDDEN
    val onlyPaused: Boolean get() = subtitles == Subtitles.HIDDEN || subtitles == Subtitles.BOTH_HIDDEN
    val blurEnglish: Boolean get() = subtitles == Subtitles.BOTH_BLURRED

    var bannerUntil by mutableLongStateOf(0L)
        private set

    private var stopAt: Double? = null
    private var stopIsSceneEnd = false
    var heldEnd = -1.0
        private set
    private val seenHere = mutableSetOf<String>()

    fun wasSeen(s: Scene) = s.seen || s.id in seenHere

    var onSceneSeen: ((Scene) -> Unit)? = null

    private fun seen(s: Scene) {
        if (seenHere.add(s.id)) onSceneSeen?.invoke(s)
    }
    private var reportedPos = episode.resume
    private var played = false
    private var watchedMs = 0L
    private var rangeFrom = -1L
    private var rangeTo = -1L
    private val rangesNew = ArrayList<io.github.pedrubik2000.kumapie.data.Span>()
    private var have = io.github.pedrubik2000.kumapie.data.Ranges.union(episode.ranges)
    private var need = need(episode.scenes)
    private fun need(of: List<Scene>) = io.github.pedrubik2000.kumapie.data.Ranges.spoken(of.filterNot { it.song }.flatMap { it.cues })

    private fun closeRange(next: Long) {
        if (rangeFrom in 0 until rangeTo) rangesNew += io.github.pedrubik2000.kumapie.data.Span(rangeFrom, rangeTo)
        rangeFrom = next
        rangeTo = next
    }
    private var lastTick = SystemClock.uptimeMillis()
    private var lastReport = SystemClock.uptimeMillis()

    init {
        player.setPlaybackSpeed(if (slow) 0.75f else 1f)
        if (player is androidx.media3.exoplayer.ExoPlayer) player.addListener(AudioAwake)
    }

    private fun startIndex(): Int = episode.resume?.let { r -> scenes.indexOfLast { it.start <= r + 0.05 } }?.coerceAtLeast(0) ?: 0

    private var beforeFirst = false

    fun begin(paused: Boolean = false) {
        if (scenes.isEmpty()) return
        atSceneEnd = false
        val at = episode.resume ?: 0.0
        beforeFirst = at < scene.start
        seek(at)
        if (!paused) {
            if (!beforeFirst && position < scene.end) stopAtSceneEnd() else stopAt = null
            player.play()
            playing = true
        }
        showBanner()
    }

    fun playScene(i: Int) {
        if (scenes.isEmpty()) return
        beforeFirst = false
        val other = i.coerceIn(0, scenes.lastIndex) != index
        index = i.coerceIn(0, scenes.lastIndex)
        atSceneEnd = false
        seek(scene.start)
        if (other && pausesAtStart(scene)) {
            player.pause()
            playing = false
        } else {
            stopAtSceneEnd()
            player.play()
            playing = true
        }
        showBanner()
    }

    fun nextScene() = playScene(index + 1)
    fun previousScene() { if (index > 0) playScene(index - 1) else { playScene(0); seek(0.0) } }
    fun replayScene() = playScene(index)

    fun replayLine() {
        val cue = currentCue() ?: return replayScene()
        replayCue(scene.cues.indexOf(cue))
    }

    fun replayCue(i: Int) {
        val cue = scene.cues.getOrNull(i) ?: return
        atSceneEnd = false
        seek((cue.start - 0.15).coerceAtLeast(scene.start))
        stopAt = minOf(cue.end + 0.25, scene.end)
        stopIsSceneEnd = stopAt == scene.end
        player.play()
        playing = true
    }
    fun seekBy(seconds: Double) = seekTo(player.currentPosition / 1000.0 + seconds)

    fun seekTo(seconds: Double, precise: Boolean = false) {
        if (scenes.isEmpty()) return
        val to = seconds.coerceIn(0.0, (duration() - (if (precise) 0.001 else 0.5)).coerceAtLeast(0.0))
        beforeFirst = to < scenes[0].start
        index = scenes.indexOfLast { it.start <= to }.coerceAtLeast(0)
        atSceneEnd = false
        seek(to, precise)
        if (playing && to < scene.end) stopAtSceneEnd() else stopAt = null
        showBanner()
    }

    private var found by mutableStateOf<List<Song>?>(null)
    private val lyrics by derivedStateOf { lyricSongs(scenes) }
    val songs: List<Song> get() = found ?: lyrics
    private val autoSkipped = mutableSetOf<Double>()

    fun useSongs(list: List<Song>) { if (list.isNotEmpty()) found = list }
    fun skipTarget(): Double? = songAt(songs, position)?.takeIf { position - it.start <= SONG_PILL_S }?.end

    fun skip() { songAt(songs, position)?.let { seekTo(it.end) } }

    fun skipIsEnding(): Boolean = songAt(songs, position)?.ending == true

    private fun stepLine(forward: Boolean): Int? = scenes.map { it.start }.let { s ->
        if (forward) lineAfter(s, position, settings.seekStep.toDouble()) else lineBefore(s, if (beforeFirst) -1 else index, position, settings.seekStep.toDouble())
    }

    fun step(forward: Boolean) {
        val i = stepLine(forward)
        if (i != null) playScene(i) else seekTo(if (forward) position + settings.seekStep else (position - settings.seekStep).coerceAtLeast(0.0))
    }

    fun nearEnd(): Boolean = position >= duration() - 1

    fun stepEnds(): Boolean = scenes.isNotEmpty() && index >= scenes.lastIndex && stepLine(true) == null && position + settings.seekStep >= duration() - 1

    private fun autoSkip() {
        val s = songAt(songs, position) ?: return
        val mode = settings.skipSongs
        if (mode == SKIP_OFF || (s.ending && mode != SKIP_BOTH) || !autoSkipped.add(s.start)) return
        seekTo(s.end)
    }

    private fun duration() = player.duration.takeIf { it > 0 }?.let { it / 1000.0 } ?: (scenes.lastOrNull()?.end ?: 0.0)

    fun togglePlay() {
        when {
            playing -> player.pause()
            atSceneEnd -> {
                atSceneEnd = false; stopAt = null; player.play(); playing = true
            }
            player.playbackState == Player.STATE_ENDED -> replayScene()
            else -> { if (position < scene.end) stopAtSceneEnd() else stopAt = null; player.play(); playing = true }
        }
        showBanner()
    }

    fun pause() {
        player.pause()
        playing = false
        showBanner()
    }

    fun rejoin(joined: List<Scene>, added: Set<String>) {
        scenes = joined
        added.forEach { if (it !in words) words[it] = Word("u", "", marked = it in episode.marked) }
    }

    fun shift(by: Double, from: Double = 0.0) {
        fun t(x: Double) = if (reversibleTiming && from == 0.0) x + by else (x + by).coerceAtLeast(0.0)
        scenes = scenes.map { s -> if (s.start < from && (!reversibleTiming || from != 0.0)) s else
            s.copy(start = t(s.start), end = t(s.end), cues = s.cues.map { it.copy(start = t(it.start), end = t(it.end)) },
                english = s.english.map { it.copy(start = t(it.start), end = t(it.end)) })
        }.sortedBy { it.start }
        stopAt = stopAt?.let { if (it < from) it else t(it) }
        if (heldEnd >= from) heldEnd = t(heldEnd)
        need = need(scenes)
    }

    fun levelOf(scene: Scene): Int? = io.github.pedrubik2000.kumapie.data.levelOf(scene, words)

    fun cycleSubtitles() = changeSubtitles(when (subtitles) {
        Subtitles.HIDDEN -> Subtitles.BOTH_HIDDEN
        Subtitles.BOTH_HIDDEN -> Subtitles.BLURRED
        Subtitles.BLURRED -> Subtitles.BOTH_BLURRED
        Subtitles.BOTH_BLURRED -> Subtitles.TARGET
        Subtitles.TARGET -> Subtitles.BOTH
        else -> Subtitles.HIDDEN
    })

    fun toggleTarget() = changeSubtitles(
        if (blurTarget) Subtitles.of(target = true, english = showEnglish) else Subtitles.of(target = !showTarget, english = showEnglish))
    fun toggleEnglish() = changeSubtitles(
        if (blurEnglish) Subtitles.BOTH else Subtitles.of(target = showTarget, english = !showEnglish))

    fun toggleSlow() {
        slow = !slow
        settings.slow = slow
        player.setPlaybackSpeed(if (slow) 0.75f else 1f)
        showBanner()
    }

    fun togglePauseAtSceneEnd() {
        pauseAtSceneEnd = !pauseAtSceneEnd
        settings.pauseAtSceneEnd = pauseAtSceneEnd
        if (player.isPlaying) stopAtSceneEnd()
        showBanner()
    }

    fun togglePlainWords() {
        plainWords = !plainWords
        settings.plainWords = plainWords
    }

    fun togglePlayThroughKnown() {
        playThroughKnown = !playThroughKnown
        settings.playThroughKnown = playThroughKnown
        if (player.isPlaying) stopAtSceneEnd()
        showBanner()
    }

    fun togglePauseAtSceneStart() {
        pauseAtSceneStart = !pauseAtSceneStart
        settings.pauseAtSceneStart = pauseAtSceneStart
        showBanner()
    }

    fun changeSubtitles(value: Subtitles) {
        subtitles = value
        settings.subtitles = value
    }

    fun livePosition(): Double {
        val p = player.currentPosition / 1000.0
        val now = SystemClock.uptimeMillis()
        if (p != clockPos || !player.isPlaying) { clockPos = p; clockAt = now }
        return clockPos + (now - clockAt) / 1000.0 * player.playbackParameters.speed
    }
    val speed: Float get() = player.playbackParameters.speed
    private var clockPos = -1.0
    private var clockAt = 0L

    fun showBanner(ms: Long = 3_000) { bannerUntil = SystemClock.uptimeMillis() + ms }
    val preview = LinePreview(player)
    fun tick() {
        val now = SystemClock.uptimeMillis()
        if (preview.origin != null) { lastTick = now; preview.tick(); return }
        position = player.currentPosition / 1000.0
        playing = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        val dt = now - lastTick
        if (playing) watchedMs += dt
        lastTick = now
        val ms = player.currentPosition
        if (playing && rangeFrom >= 0 && ms >= rangeTo && ms - rangeTo <= dt * speed + 300) rangeTo = ms else closeRange(if (playing) ms else -1)
        if (scenes.isEmpty()) return
        if (playing) autoSkip()
        if (beforeFirst && position >= scene.start) {
            beforeFirst = false
            if (playing && pausesAtStart(scene)) { player.pause(); playing = false; seek(scene.start) } else stopAtSceneEnd()
        }

        if (playing) heldEnd = -1.0
        if (playing && position >= scene.end) seen(scene)
        stopAt?.let { stop ->
            if (playing && position >= stop) {
                player.pause()
                playing = false
                atSceneEnd = stopIsSceneEnd
                heldEnd = if (stopIsSceneEnd) scene.cues.maxOfOrNull { it.end }?.coerceAtMost(scene.end) ?: scene.end else stop - 0.25
                stopAt = null
                if (atSceneEnd) seen(scene)
            }
        }
        if (!atSceneEnd) {
            val i = scenes.indexOfLast { it.start <= position }
            if (i > index && (position >= scene.end || !pausesAtEnd(scene))) {
                if (i > index + 1) android.util.Log.w("kumapie", "line jump: ${index + 1} -> ${i + 1} at %.2f s (line ended %.2f s, tick %d ms)".format(position, scene.end, dt))
                index = i
                if (pausesAtStart(scene) && playing) {
                    player.pause()
                    playing = false
                    seek(scene.start)
                } else {
                    stopAtSceneEnd()
                }
                showBanner()
            }
        }
        if (now - lastReport > 20_000) report()
    }

    fun currentCue(): Cue? {
        val cues = scene.cues
        if (cues.isEmpty()) return null
        return cuesNow().lastOrNull { it in cues } ?: cues.lastOrNull { it.start <= position + 0.05 }
    }

    fun report() {
        lastReport = SystemClock.uptimeMillis()
        val watched = watchedMs / 1000.0
        val pos = position
        closeRange(rangeTo.takeIf { rangeFrom >= 0 } ?: -1)
        val ranges = rangesNew.toList()
        rangesNew.clear()
        have = io.github.pedrubik2000.kumapie.data.Ranges.union(have + ranges)
        val done = ranges.isNotEmpty() && io.github.pedrubik2000.kumapie.data.Ranges.watched(need, have)
        if (watched >= 1) played = true
        if (!played || (watched < 1 && reportedPos == pos)) return
        reportedPos = pos
        watchedMs = 0
        io.github.pedrubik2000.kumapie.data.Pending.track(AppScope.launch { runCatching { api.progress(episode.id, pos, watched, ranges, done) } })
    }

    private fun seek(target: Double, precise: Boolean = false) {
        val seconds = target.coerceAtLeast(0.0)
        val ms = if (precise) Math.round(seconds * 1000) else (seconds * 1000).toLong()
        if (precise || kotlin.math.abs(player.currentPosition - ms) >= 200) player.seekTo(ms)
        position = seconds
        heldEnd = -1.0
    }

    private fun pausesAtStart(s: Scene) = pauseAtSceneStart && !known(s)
    private fun pausesAtEnd(s: Scene) = pauseAtSceneEnd && !known(s)
    private fun known(s: Scene) = playThroughKnown && levelOf(s) == 0 &&
        s.cues.none { c -> c.segments.any { seg -> seg.word?.let { words[it]?.shownFor(seg.text) } == "d" } }

    private fun stopAtSceneEnd() {
        if (pausesAtEnd(scene)) {
            stopAt = scene.end
            stopIsSceneEnd = true
        } else {
            stopAt = null
        }
    }
}
