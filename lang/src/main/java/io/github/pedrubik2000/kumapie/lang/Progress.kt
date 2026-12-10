package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.i18n.tr
import android.os.Build
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Ranges
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Span
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

class Progress internal constructor(dir: File, private val settings: Settings?) {
    private val mine = File(dir, "progress.json")
    private val othersFile = File(dir, "progress-others.json")
    private val lock = Mutex()
    @Volatile private var data: JSONObject = runCatching { JSONObject(mine.readText()) }.getOrDefault(empty())
    @Volatile private var others: JSONObject = runCatching { JSONObject(othersFile.readText()) }.getOrDefault(JSONObject())
    @Volatile var merged: View = merge()
        private set

    val device: String = settings?.prefs?.let { p -> p.getString("progress_device", null) ?: "${Build.MODEL}-${UUID.randomUUID().toString().take(6)}"
        .also { p.edit().putString("progress_device", it).apply() } } ?: "test"

    class View(
        val pos: Map<String, Double>,
        val watch: Map<String, Double>,
        val lookups: Map<String, Int>,
        val marked: Set<String>,
        val gloss: Map<String, String>,
        val unwatched: Map<String, Long> = emptyMap(),
        val posAt: Map<String, Long> = emptyMap(),
        val langWatch: Map<String, Map<String, Double>> = emptyMap(),
        val ranges: Map<String, List<Span>> = emptyMap(),
        val done: Set<String> = emptySet(),
    )


    fun record(episode: String, pos: Double?, watched: Double, lang: String? = null,
               ranges: List<Span> = emptyList(), done: Boolean = false) = change {
        val now = now()
        if (ranges.isNotEmpty()) addRanges(it, episode, ranges, now)
        if (done) it.child("done").put(episode, now)
        if (pos != null) it.getJSONObject("pos").put(episode, JSONArray().put(pos).put(now))
        it.remove("seen")
        if (watched > 0) it.getJSONObject("watch").let { w -> w.put(studyDay(), w.optDouble(studyDay(), 0.0) + minOf(watched, 600.0)) }
        if (watched > 0 && lang != null) {
            val lw = it.optJSONObject("lwatch") ?: JSONObject().also { o -> it.put("lwatch", o) }
            val w = lw.optJSONObject(lang) ?: JSONObject().also { o -> lw.put(lang, o) }
            w.put(studyDay(), w.optDouble(studyDay(), 0.0) + minOf(watched, 600.0))
        }
    }

    fun lookup(word: String): Int {
        change { it.getJSONObject("lookups").let { l -> l.put(word, l.optInt(word) + 1) } }
        return merged.lookups[word] ?: 1
    }

    fun unwatch(episode: String) = change {
        val now = now()
        it.optJSONObject("ranges")?.remove(episode)
        it.optJSONObject("done")?.remove(episode)
        (it.optJSONObject("unwatched") ?: JSONObject().also { u -> it.put("unwatched", u) }).put(episode, now)
        it.getJSONObject("pos").put(episode, JSONArray().put(0.0).put(now))
    }

    private fun addRanges(d: JSONObject, episode: String, ranges: List<Span>, now: Long) {
        val unwatched = merged.unwatched[episode] ?: -1
        val old = d.child("ranges").optJSONArray(episode)?.takeIf { it.getLong(0) > unwatched }
        d.child("ranges").put(episode, JSONArray().put(old?.getLong(0) ?: maxOf(now, unwatched + 1))
            .put(Ranges.json(Ranges.union(Ranges.parse(old?.getJSONArray(1)) + ranges))))
    }

    private fun JSONObject.child(name: String): JSONObject = optJSONObject(name) ?: JSONObject().also { put(name, it) }

    fun mark(word: String, known: Boolean) = change { it.getJSONObject("marked").put(word, JSONArray().put(known).put(now())) }

    private fun change(edit: (JSONObject) -> Unit) = synchronized(this) {
        val d = JSONObject(data.toString())
        edit(d)
        data = d
        mine.replaceText(d.toString())
        merged = merge()
    }


    suspend fun sync(api: io.github.pedrubik2000.kumapie.data.Api?) = lock.withLock {
        runCatching {
            val settings = settings?.takeIf { it.server.isNotEmpty() } ?: return@withLock
            val fromPc = api?.let { runCatching { it.devicesProgress(device, data) }.onFailure { Log.w("kumapie", "progress to the PC: $it") }.getOrNull() }
                ?: return@withLock
            val pcText = runCatching { api.history() }.getOrNull()?.let { JSONObject(it).toString() }
            val o = JSONObject()
            fromPc.keys().forEach { dev -> if (dev != device) o.put(dev, fromPc.getJSONObject(dev)) }
            (pcText?.let(::JSONObject) ?: others.optJSONObject("pc"))?.let { o.put("pc", it) }
            Log.i("kumapie", "progress: ${fromPc.length()} devices from the PC")
            others = o
            othersFile.writeText(o.toString())
            File(othersFile.parentFile, SINCE).delete()

            merged = merge()
            if (api != null) {
                val sent = merged.unwatched.hashCode() * 31 + merged.ranges.hashCode()
                if (settings.prefs.getInt("device_seen_sent", 0) != sent) {
                    runCatching { api.deviceSeen(merged.unwatched, merged.ranges) }
                        .onSuccess { settings.prefs.edit().putInt("device_seen_sent", sent).apply() }
                        .onFailure { Log.w("kumapie", "device seen not sent: $it") }
                }
            }
        }.onFailure { Log.w("kumapie", "progress sync: $it") }
    }



    fun stats(shows: List<io.github.pedrubik2000.kumapie.data.Show> = emptyList()): io.github.pedrubik2000.kumapie.data.Stats =
        statsOf(merged, shows, java.time.LocalDate.parse(studyDay()))


    fun devices(): View = merge(skip = "pc")

    private fun merge(skip: String? = null): View =
        merge(listOf(data) + others.keys().asSequence().filter { it != skip }.mapNotNull { others.optJSONObject(it) }.toList())

    internal fun parts(): JSONObject = DeviceCache.withOwn(others, device, data)

    fun readPlace(keys: List<String>): String? = ReadPlaceLine.of(parts(), keys, labels = runCatching { JSONObject(labelsFile.readText()) }.getOrNull())

    suspend fun readPlaceFor(titles: List<String>, prefs: android.content.SharedPreferences, manga: Long? = null, anime: suspend () -> Int? = { null }): String? {
        val al = manga ?: runCatching { anime()?.let { io.github.pedrubik2000.kumapie.data.AniList.sourceManga(it, prefs) } }
            .onFailure { Log.w("kumapie", "place: no manga id: $it") }.getOrNull()
        val keys = listOfNotNull(al?.let { "al:$it" }) + titles.filter { it.isNotBlank() }.mapNotNull { kumahub.srs.SyncProtocol.itemKey(null, it) }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { readPlace(keys) }
    }

    private val labelsFile = File(dir, LABELS)

    fun placeKeys(): String = parts().let { p -> p.keys().asSequence().joinToString("; ") { d ->
        "$d: " + listOf("read", "books").joinToString(" ") { m -> "$m=" + (p.optJSONObject(d)?.optJSONObject(m)?.keys()?.asSequence()?.toList() ?: emptyList<String>()) } } }

    internal fun useOthers(o: JSONObject) = synchronized(this) {
        val old = others
        if (o.length() == old.length() && o.keys().asSequence().all { old.opt(it) === o.get(it) }) return@synchronized
        othersFile.replaceText(o.toString())
        others = o
        merged = merge()
    }

    companion object {
        private var lastMerge: Pair<List<JSONObject>, View>? = null

        fun merge(parts: List<JSONObject>): View = synchronized(this) {
            lastMerge?.takeIf { (k, _) -> k.size == parts.size && k.indices.all { k[it] === parts[it] } }?.second
                ?: mergeOf(parts).also { lastMerge = parts.toList() to it }
        }

        private fun mergeOf(parts: List<JSONObject>): View {
            val pos = HashMap<String, Pair<Double, Long>>()
            val unwatched = HashMap<String, Long>()
            val watch = HashMap<String, Double>()
            val langWatch = HashMap<String, HashMap<String, Double>>()
            val lookups = HashMap<String, Int>()
            val gloss = HashMap<String, String>()
            val ranges = ArrayList<Map<String, Pair<Long, List<Span>>>>()
            val done = HashMap<String, Long>()
            for (p in parts) {
                p.optJSONObject("ranges")?.let { o ->
                    ranges += o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { it.getLong(0) to Ranges.parse(it.getJSONArray(1)) } }
                }
                p.optJSONObject("done")?.let { o -> for (k in o.keys()) done[k] = maxOf(done[k] ?: 0, o.getLong(k)) }
                p.optJSONObject("pos")?.let { o ->
                    for (k in o.keys()) {
                        val a = o.getJSONArray(k)
                        if ((pos[k]?.second ?: -1) <= a.optLong(1)) pos[k] = a.getDouble(0) to a.optLong(1)
                    }
                }
                p.optJSONObject("unwatched")?.let { o -> for (k in o.keys()) unwatched[k] = maxOf(unwatched[k] ?: 0, o.getLong(k)) }
                p.optJSONObject("watch")?.let { o -> for (k in o.keys()) watch[k] = (watch[k] ?: 0.0) + o.getDouble(k) }
                p.optJSONObject("lwatch")?.let { o ->
                    for (l in o.keys()) o.getJSONObject(l).let { w -> val m = langWatch.getOrPut(l) { HashMap() }; for (k in w.keys()) m[k] = (m[k] ?: 0.0) + w.getDouble(k) }
                }
                p.optJSONObject("lookups")?.let { o -> for (k in o.keys()) lookups[k] = (lookups[k] ?: 0) + o.getInt(k) }
                p.optJSONObject("gloss")?.let { o -> for (k in o.keys()) gloss[k] = o.getString(k) }
            }
            return View(pos.mapValues { it.value.first }, watch, lookups, newestMarks(parts), gloss, unwatched,
                pos.mapValues { it.value.second }, langWatch, stillWatched(ranges, unwatched),
                done.filter { (ep, at) -> at > (unwatched[ep] ?: -1) }.keys)
        }

        internal const val SINCE = "devices/since.json"
        const val LABELS = "devices/labels.json"
        fun newestMarks(parts: List<JSONObject>): Set<String> {
            val latest = HashMap<String, Pair<Boolean, Long>>()
            for (p in parts) p.optJSONObject("marked")?.let { m ->
                for (k in m.keys()) {
                    val a = m.optJSONArray(k) ?: continue
                    if ((latest[k]?.second ?: -1) <= a.optLong(1)) latest[k] = a.getBoolean(0) to a.optLong(1)
                }
            }
            return latest.filterValues { it.first }.keys
        }

        @Volatile private var one: Progress? = null

        fun of(context: Context): Progress = one ?: synchronized(this) {
            one ?: Progress(context.applicationContext.filesDir, Settings(context.applicationContext)).also { one = it }
        }


        private fun empty() = JSONObject().put("pos", JSONObject()).put("watch", JSONObject())
            .put("lookups", JSONObject()).put("marked", JSONObject())

        private fun now() = System.currentTimeMillis() / 1000

        fun stillWatched(parts: List<Map<String, Pair<Long, List<Span>>>>, unwatched: Map<String, Long>): Map<String, List<Span>> =
            parts.flatMap { it.entries }.filter { (ep, r) -> r.first > (unwatched[ep] ?: -1) }
                .groupBy({ it.key }, { it.value.second }).mapValues { Ranges.union(it.value.flatten()) }

        fun daysIn(lang: String, v: View, sceneLang: Map<String, String>): Map<String, Double> {
            val share = if (sceneLang.isEmpty()) 1.0 else sceneLang.values.count { it == lang }.toDouble() / sceneLang.size
            val own = v.langWatch[lang].orEmpty()
            return v.watch.mapValues { (day, all) ->
                val split = v.langWatch.values.sumOf { it[day] ?: 0.0 }
                (own[day] ?: 0.0) + (all - split).coerceAtLeast(0.0) * share
            }
        }

        fun sceneLang(v: View, shows: List<io.github.pedrubik2000.kumapie.data.Show>): Map<String, String> {
            val epLang = shows.flatMap { s -> s.episodes.map { it.id to s.lang } }.toMap()
            return v.ranges.keys.mapNotNull { ep -> epLang[ep]?.let { ep to it } }.toMap()
        }

        fun homeTotal(lang: String, v: View, shows: List<io.github.pedrubik2000.kumapie.data.Show>, known: Int,
                      today: java.time.LocalDate = today()): io.github.pedrubik2000.kumapie.data.LangTotal {
            val (now, week, total) = totals(daysIn(lang, v, sceneLang(v, shows)), today)
            return io.github.pedrubik2000.kumapie.data.LangTotal(now, week, total, known)
        }

        fun studyDay(): String = today().toString()

        fun today(): java.time.LocalDate = LocalDateTime.now().minusHours(4).toLocalDate()

        fun totals(days: Map<String, Double>, today: java.time.LocalDate = today()): Triple<Double, Double, Double> =
            Triple(days[today.toString()] ?: 0.0, (0L..6L).sumOf { days[today.minusDays(it).toString()] ?: 0.0 }, days.values.sum())

        fun statsOf(m: View, shows: List<io.github.pedrubik2000.kumapie.data.Show>, today: java.time.LocalDate): io.github.pedrubik2000.kumapie.data.Stats {
            fun day(d: java.time.LocalDate) = m.watch[d.toString()] ?: 0.0
            var streak = 0
            var d = if (day(today) < 60) today.minusDays(1) else today
            while (day(d) >= 60) { streak++; d = d.minusDays(1) }
            val top = m.lookups.entries.sortedWith(compareBy({ -it.value }, { it.key })).take(10)
                .map { io.github.pedrubik2000.kumapie.data.TopLookup(it.key, it.value, m.gloss[it.key] ?: "") }
            val (now, week, total) = totals(m.watch, today)
            return io.github.pedrubik2000.kumapie.data.Stats(
                days = m.watch, today = now, week = week, total = total,
                streak = streak, scenesSeen = shows.sumOf { s -> s.episodes.sumOf { it.seen } }, scenesTotal = shows.sumOf { s -> s.episodes.sumOf { it.scenes } },
                lookups = m.lookups.values.sum(), wordsLookedUp = m.lookups.size, topLookups = top, markedKnown = m.marked.count { k -> markWord(k)?.let { Noise.isNoise(it, io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) } != true },
                shows = shows.map { s -> io.github.pedrubik2000.kumapie.data.ShowProgress(s.title, s.episodes.sumOf { it.seen }, s.episodes.sumOf { it.scenes }) }
                    .sortedByDescending { it.seen },
            )
        }
    }
}
