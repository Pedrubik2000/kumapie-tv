package io.github.pedrubik2000.kumapie.mobile.offline

import android.content.Context
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.i18n.tr
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.lang.Languages
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.openSrs
import io.github.pedrubik2000.kumapie.lang.sync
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
import java.io.IOException

class Library(context: Context, val settings: Settings) {
    private val appContext = context.applicationContext
    val showMeta by lazy { io.github.pedrubik2000.kumapie.mobile.local.ShowMeta(appContext).also { m ->
        Thread { runCatching { m.fillYouTube() } }.start()
    } }
    val pending = Pending(context)
    private val kit = run {
        io.github.pedrubik2000.kumapie.lang.LangKit.get(context, settings)
    }
    val yomitan = kit.yomitan.also {
        if (settings.owner.isNotBlank()) io.github.pedrubik2000.kumapie.mobile.local.SyncWorker.run { schedule(context); now(context) }
        io.github.pedrubik2000.kumapie.lang.YomitanUpdateWorker.schedule(context)
        if (io.github.pedrubik2000.kumapie.mobile.local.Subscriptions(context).all().isNotEmpty()) io.github.pedrubik2000.kumapie.mobile.local.SubscriptionWorker.schedule(context)
    }
    val languages: Languages = kit.languages
    val miner: Miner get() = kit.miner
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val showsCache = File(context.filesDir, "shows.json")
    val local = LocalEpisodes(context)
    val progress = Progress.of(context).also { p ->
        if (!settings.prefs.getBoolean("progress_migrated", false)) {
            settings.prefs.all.filterKeys { it.startsWith("resume_") }.forEach { (k, v) -> p.record(k.removePrefix("resume_"), (v as Float).toDouble(), 0.0) }
            languages.all.forEach { l -> l.known.markedWords.forEach { p.mark(l.markKey(it), true) } }
            settings.prefs.edit().putBoolean("progress_migrated", true).apply()
        }
    }

    val srs: Map<String, kumahub.srs.Srs> by lazy {
        languages.all.associate { it.lang.code to openSrs(appContext, settings.owner) }
    }

    private suspend fun sendSrs() {
        if (settings.owner.isEmpty()) return
        val api = runCatching { api }.getOrNull() ?: return
        for ((lang, s) in srs) runCatching { s.sync { api.srsSync(lang, it) } }
            .onSuccess { n ->
                val cards = withContext(Dispatchers.IO) { s.cards() }
                android.util.Log.i("kumapie", "srs $lang: $n rows in, ${cards.size} cards, ${cards.count { kumahub.srs.Srs.state(it.due) == "d" }} due, seq ${s.meta("sync_seq")}")
            }
            .onFailure { android.util.Log.w("kumapie", "srs $lang: not synced: $it") }
    }

    suspend fun syncProgress() {
        sendPersonal()
        sendSrs()
        sendKnownLists()
        if (languages.all.none { it.known.ready }) return
        progress.sync(runCatching { api }.getOrNull())
        val marked = progress.merged.marked
        languages.all.forEach { l -> l.known.useMarked(marked.mapNotNull(l::wordOfMark).toSet()) }
        sendKnownWords()
        sendWatch()
    }

    suspend fun leavePc() {
        val api = api
        io.github.pedrubik2000.kumapie.lang.LeavePc.run(appContext, api, settings.server, settings.owner, languages.all,
            io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs))
        settings.server = ""
    }

    private suspend fun sendPersonal() {
        val api = runCatching { api }.getOrNull() ?: return
        yomitan.personal.sync(api::personalDictionary)
    }

    private suspend fun sendKnownLists() {
        val api = runCatching { api }.getOrNull() ?: return
        for (l in languages.all) runCatching { l.known.useLists(api.knownLists(l.lang.code, l.known.listsBody())) }
            .onFailure { android.util.Log.w("kumapie", "known lists: ${l.lang.code} not synced: $it") }
    }

    fun syncKnownLists() { background.launch { sendKnownLists() } }

    fun syncPersonal() { background.launch { sendPersonal() } }

    private suspend fun sendWatch() {
        val api = runCatching { api }.getOrNull() ?: return
        val shows = lastShows.takeIf { it.isNotEmpty() } ?: return
        val v = progress.devices()
        val watch = shows.map { it.lang }.toSet().associateWith { Progress.daysIn(it, v, Progress.sceneLang(v, shows)) }
        val hash = watch.hashCode().toString()
        if (settings.prefs.getString("watch_sent", null) == hash) return
        runCatching { api.deviceWatch(watch) }.onSuccess { settings.prefs.edit().putString("watch_sent", hash).apply() }
            .onFailure { android.util.Log.w("kumapie", "watch time not sent: $it") }
    }

    @Volatile private var lastShows: List<Show> = emptyList()

    private suspend fun sendKnownWords() {
        val api = runCatching { api }.getOrNull() ?: return
        for (l in languages.all.filter { it.known.ready }) {
            val words = withContext(Dispatchers.Default) { l.known.knownList() }
            val hash = words.hashCode().toString()
            val key = "known_sent2_${l.lang.code}"
            if (settings.prefs.getString(key, null) == hash) { android.util.Log.i("kumapie", "known words: ${l.lang.code} unchanged"); continue }
            runCatching { api.knownWords(l.lang.code, words) }
                .onSuccess {
                    settings.prefs.edit().putString(key, hash).apply()
                    android.util.Log.i("kumapie", "known words: ${l.lang.code} ${words.size} sent")
                }
                .onFailure { android.util.Log.w("kumapie", "known words: ${l.lang.code} not sent: $it") }
        }
    }

    private var syncSoon: kotlinx.coroutines.Job? = null

    private fun syncLater() {
        if (syncSoon?.isActive == true) return
        syncSoon = background.launch { kotlinx.coroutines.delay(180_000); syncProgress() }
    }

    val api: Api get() = Api(settings.server, settings.owner)

    private var addonsFor: Pair<List<String>, io.github.pedrubik2000.kumapie.data.Addons>? = null
    val discovery: io.github.pedrubik2000.kumapie.data.Discovery get() = if (settings.server.isNotEmpty()) api else settings.addons.let { urls ->
        addonsFor?.takeIf { it.first == urls }?.second ?: io.github.pedrubik2000.kumapie.data.Addons(urls, settings.prefs).also { addonsFor = urls to it }
    }

    private fun playableHere(shows: List<Show>) = if (settings.server.isNotEmpty()) shows else shows.map { s -> s.copy(episodes = s.episodes.filter { e ->
        LocalEpisodes.isLocal(e.id) && local.video(e.id).exists() }) }.filter { it.episodes.isNotEmpty() }
    suspend fun shows(saved: Boolean = false): Pair<List<Show>, Boolean> {
        showMeta
        val api = api
        val mine = withContext(Dispatchers.IO) { local.shows() }
        val t0 = android.os.SystemClock.uptimeMillis()
        val (pc, offline) = runCatching {
            check(!saved)
            check(settings.server.isNotEmpty()) { "no server" }
            val json = api.showsJson()
            pending.flush(api, force = true)
            withContext(Dispatchers.IO) { showsCache.writeText(json) }
            api.parseShows(json) to false
        }.getOrElse { e ->
            val cached = withContext(Dispatchers.IO) { if (showsCache.exists()) showsCache.readText() else null }
            if (cached == null && mine.isEmpty() && settings.server.isNotEmpty()) throw e
            (cached?.let { api.parseShows(it) } ?: emptyList()) to true
        }
        if (!saved) android.util.Log.i("kumapie", "shows: PC ${android.os.SystemClock.uptimeMillis() - t0} ms${if (offline) " (no answer)" else ""}")
        val pcOwn = pc.map { s -> s.copy(episodes = s.episodes.filterNot { LocalEpisodes.isLocal(it.id) }) }.filter { it.episodes.isNotEmpty() }
        val pcPoster = pc.flatMap { s -> s.episodes.map { it.id to s.poster } }.toMap()
        val pcCount = pc.flatMap { s -> s.episodes.map { it.id to it } }.toMap()
        val mineShown = mine.map { s -> s.copy(episodes = s.episodes.map { e -> pcCount[e.id]?.let { p -> e.copy(easy = p.easy, scenes = p.scenes, seen = p.seen, watchedFlag = p.watchedFlag) } ?: e }) }
            .map { s -> if (s.poster.isNotEmpty()) s else s.copy(poster = s.episodes.firstNotNullOfOrNull { pcPoster[it.id]?.ifEmpty { null } } ?: "") }
        val m = progress.merged
        return withContext(Dispatchers.IO) { playableHere(mineShown + pcOwn) }.also { lastShows = it }.map { s ->
            s.copy(episodes = s.episodes.map { e -> e.copy(resume = m.pos[e.id] ?: e.resume, resumedAt = maxOf(e.resumedAt, m.posAt[e.id] ?: 0),
                seen = if (e.id in m.unwatched && m.ranges[e.id].isNullOrEmpty()) 0 else e.seen,
                watchedFlag = (e.watchedFlag && e.id !in m.unwatched) || e.id in m.done) })
        } to offline
    }

    suspend fun episode(id: String): EpisodeDetail {
        val api = api
        suspend fun parse(json: String, work: (EpisodeDetail) -> String = { it.work }) = withContext(Dispatchers.Default) {
            withSeen(api.parseEpisode(json).let { it.copy(work = work(it)) }.let { languages.of(it.lang).known.run { refreshDue(); apply(it) } })
        }
        if (LocalEpisodes.isLocal(id)) {
            val json = withContext(Dispatchers.IO) { local.json(id).readText() }
            val detail = parse(json) { d -> local.meta(local.showId(d.show))?.optJSONObject("title")?.optString("ja").orEmpty() }
            val video = local.video(id).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }
                ?: settings.server.takeIf { it.isNotBlank() }?.let { "$it/api/sync/${settings.owner}/$id/video.mp4" }.orEmpty()
            return detail.copy(video = video, resume = progress.merged.pos[id])
        }
        suspend fun fetch() = runCatching {
            val first = api.episodeJson(id)
            if (pending.count() > 0 && pending.flush(api, force = true)) api.episodeJson(id) else first
        }.getOrNull()
        val json = fetch() ?: throw IOException(tr("The PC doesn't answer."))
        val detail = parse(json)
        return detail.copy(resume = progress.merged.pos[id] ?: pending.lastPosition(id) ?: detail.resume)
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
        if (settings.server.isNotEmpty()) pending.add(Pending.progress(id, 0.0, 0.0))
        syncLater()
    }

    private val episodeCache = java.util.concurrent.ConcurrentHashMap<String, EpisodeDetail>()

    fun backend(lang: String = "ja"): Backend {
        val here = NoPcBackend(progress, lang, { languages.ofWord(it, lang) }, { surface, _ -> "tts:$surface" }, { languages.of(lang).voice.speak(it) }, ::syncLater)
        return if (settings.server.isEmpty()) here else OfflineBackend(api, pending, here)
    }

}

private class OfflineBackend(
    private val api: Api,
    private val pending: Pending,
    private val here: NoPcBackend,
) : Backend by here {

    override suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<io.github.pedrubik2000.kumapie.data.Span>, done: Boolean) {
        here.progress(episode, pos, watched, ranges, done)
        pending.add(Pending.progress(episode, pos, 0.0))
        pending.flush(api)
    }

    override fun definitionAudio(scene: String, line: Int, word: String): String = api.definitionAudio(scene, line, word)
}
