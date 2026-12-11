package io.github.pedrubik2000.kumapie.mobile.offline

import android.content.Context
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.i18n.tr
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.lang.Languages
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.NoPcBackend
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.mobile.local.LocalEpisodes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class Library(context: Context, val settings: Settings) {
    private val appContext = context.applicationContext
    val showMeta by lazy { io.github.pedrubik2000.kumapie.mobile.local.ShowMeta(appContext).also { m ->
        Thread { runCatching { m.fillYouTube() } }.start()
    } }
    private val kit = run {
        io.github.pedrubik2000.kumapie.lang.LangKit.get(context, settings)
    }
    val yomitan = kit.yomitan.also {
        io.github.pedrubik2000.kumapie.lang.YomitanUpdateWorker.schedule(context)
        if (io.github.pedrubik2000.kumapie.mobile.local.Subscriptions(context).all().isNotEmpty()) io.github.pedrubik2000.kumapie.mobile.local.SubscriptionWorker.schedule(context)
    }
    val languages: Languages = kit.languages
    val miner: Miner get() = kit.miner
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val local = LocalEpisodes(context)
    val progress = Progress.of(context).also { p ->
        if (!settings.prefs.getBoolean("progress_migrated", false)) {
            settings.prefs.all.filterKeys { it.startsWith("resume_") }.forEach { (k, v) -> p.record(k.removePrefix("resume_"), (v as Float).toDouble(), 0.0) }
            languages.all.forEach { l -> l.known.markedWords.forEach { p.mark(l.markKey(it), true) } }
            settings.prefs.edit().putBoolean("progress_migrated", true).apply()
        }
    }

    fun syncProgress() {
        if (languages.all.none { it.known.ready }) return
        val marked = progress.merged.marked
        languages.all.forEach { l -> l.known.useMarked(marked.mapNotNull(l::wordOfMark).toSet()) }
    }

    private var syncSoon: kotlinx.coroutines.Job? = null

    private fun syncLater() {
        if (syncSoon?.isActive == true) return
        syncSoon = background.launch { kotlinx.coroutines.delay(180_000); syncProgress() }
    }

    private var addonsFor: Pair<List<String>, io.github.pedrubik2000.kumapie.data.Addons>? = null
    val discovery: io.github.pedrubik2000.kumapie.data.Discovery get() = settings.addons.let { urls ->
        addonsFor?.takeIf { it.first == urls }?.second ?: io.github.pedrubik2000.kumapie.data.Addons(urls, settings.prefs).also { addonsFor = urls to it }
    }

    private fun playableHere(shows: List<Show>) = shows.map { s -> s.copy(episodes = s.episodes.filter { e ->
        LocalEpisodes.isLocal(e.id) && local.video(e.id).exists() }) }.filter { it.episodes.isNotEmpty() }
    suspend fun shows(saved: Boolean = false): Pair<List<Show>, Boolean> {
        showMeta
        val mine = withContext(Dispatchers.IO) { local.shows() }
        val m = progress.merged
        return withContext(Dispatchers.IO) { playableHere(mine) }.map { s ->
            s.copy(episodes = s.episodes.map { e -> e.copy(resume = m.pos[e.id] ?: e.resume, resumedAt = maxOf(e.resumedAt, m.posAt[e.id] ?: 0),
                seen = if (e.id in m.unwatched && m.ranges[e.id].isNullOrEmpty()) 0 else e.seen,
                watchedFlag = (e.watchedFlag && e.id !in m.unwatched) || e.id in m.done) })
        } to false
    }

    suspend fun episode(id: String): EpisodeDetail {
        suspend fun parse(json: String, work: (EpisodeDetail) -> String = { it.work }) = withContext(Dispatchers.Default) {
            withSeen(io.github.pedrubik2000.kumapie.data.parseEpisode(json).let { it.copy(work = work(it)) }.let { languages.of(it.lang).known.run { refreshDue(); apply(it) } })
        }
        val json = withContext(Dispatchers.IO) { local.json(id).readText() }
        val detail = parse(json) { d -> local.meta(local.showId(d.show))?.optJSONObject("title")?.optString("ja").orEmpty() }
        val video = local.video(id).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }.orEmpty()
        return detail.copy(video = video, resume = progress.merged.pos[id])
    }

    private fun withSeen(d: EpisodeDetail): EpisodeDetail {
        val m = progress.merged
        val unwatched = d.id in m.unwatched
        val ranges = io.github.pedrubik2000.kumapie.data.Ranges.union((if (unwatched) emptyList() else d.ranges) + m.ranges[d.id].orEmpty())
        return d.copy(ranges = ranges, scenes = d.scenes.map { s ->
            s.copy(seen = (s.seen && !unwatched) || ranges.any { s.middle in it.start..it.end })
        })
    }

    suspend fun stats(): io.github.pedrubik2000.kumapie.data.Stats {
        syncProgress()
        return progress.stats(runCatching { shows().first }.getOrDefault(emptyList()))
    }

    suspend fun langProgress(lang: String, shows: List<Show>) = withContext(Dispatchers.IO) {
        Progress.homeTotal(lang, progress.merged, shows, languages.of(lang).known.knownCount())
    }

    suspend fun allEpisodes(shows: List<Show>, progress: (String) -> Unit = {}): List<Pair<Show, EpisodeDetail>> = kotlinx.coroutines.coroutineScope {
        val list = shows.flatMap { s -> s.episodes.map { s to it } }
        shows.map { it.lang }.toSet().forEach { languages.of(it).known.refreshDue() }
        val sem = kotlinx.coroutines.sync.Semaphore(4)
        val n = java.util.concurrent.atomic.AtomicInteger()
        list.map { (show, ep) ->
            async {
                sem.withPermit {
                    progress(tr("Reading episodes %1\$d of %2\$d…", n.incrementAndGet(), list.size))
                    val detail = episodeCache[ep.id]?.let(::withSeen) ?: runCatching { episode(ep.id) }.getOrNull()?.also { episodeCache[ep.id] = it }
                    detail?.let { show to it }
                }
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun markWatched(id: String) {
        val detail = episodeCache[id] ?: episode(id)
        val end = maxOf(detail.duration, detail.scenes.maxOfOrNull { it.end } ?: 0.0)
        progress.record(id, null, 0.0,
            ranges = listOf(io.github.pedrubik2000.kumapie.data.Span(0, (end * 1000).toLong())), done = true)
        syncLater()
    }

    suspend fun markUnwatched(id: String) {
        progress.unwatch(id)
        syncLater()
    }

    private val episodeCache = java.util.concurrent.ConcurrentHashMap<String, EpisodeDetail>()

    fun backend(lang: String = "ja"): Backend =
        NoPcBackend(progress, lang, { languages.ofWord(it, lang) }, { surface, _ -> "tts:$surface" }, { languages.of(lang).voice.speak(it) }, ::syncLater)

}
