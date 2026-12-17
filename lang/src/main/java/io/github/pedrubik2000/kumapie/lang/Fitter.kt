package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.StreamedEpisode
import io.github.pedrubik2000.kumapie.data.StreamKeys
import io.github.pedrubik2000.kumapie.player.LiveLines
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val FIT_WAIT = 20_000L
private const val BORROWED_WAIT = 6_000L
private const val INDEX_WAIT = 3_000L
private const val TORRENT_WAIT = 30_000L
private const val LANDING = 600L
private const val FIT = "|fit"
private val CHECKSUM = Regex("""[\[(][0-9A-Fa-f]{8}[\])]""")

open class FitKeys {
    fun fitWait(own: Boolean, borrowed: Boolean, reading: Boolean): Long = if (!reading || own) 0 else if (borrowed) BORROWED_WAIT else FIT_WAIT

    fun offKey(id: String, file: String = "") = "alone_off_" + StreamedEpisode.addonId(id) + if (file.isEmpty()) "" else "|$file"

    fun forgetFit(prefs: SharedPreferences, id: String, file: String = "") = prefs.edit().remove(offKey(id, file)).remove(offKey(id, file) + FIT).apply()

    fun isTrue(v: Any?) = v == true || v == "true"

    fun flag(prefs: SharedPreferences, key: String) = isTrue(prefs.all[key])

    fun staleOffsets(all: Map<String, *>): List<String> = all.filter { (k, v) ->
        k.startsWith("alone_off_") && !k.endsWith("|hand") && !k.endsWith("|nudge") && v is Number && kotlin.math.abs(v.toFloat()) > 30f && !isTrue(all[k + "|hand"])
    }.keys.toList()

    fun cleanOffsets(prefs: SharedPreferences) {
        if (prefs.all[StreamKeys.DONE] == true) return
        prefs.edit().apply { staleOffsets(prefs.all).forEach(::remove) }.putBoolean(StreamKeys.DONE, true).apply()
    }

    protected fun handKey(prefs: SharedPreferences, id: String) = keptKey(prefs, id) + "|hand"

    protected fun nudgeKey(prefs: SharedPreferences, id: String) = keptKey(prefs, id) + "|nudge"

    fun handed(prefs: SharedPreferences, id: String) = flag(prefs, handKey(prefs, id)) && isHand(nudge(prefs, id))

    private fun keptKey(prefs: SharedPreferences, id: String) = offKey(id, prefs.getString(fileKey(id), "").orEmpty())

    fun nudge(prefs: SharedPreferences, id: String): Double = prefs.getFloat(nudgeKey(prefs, id), 0f).toDouble()

    fun kept(prefs: SharedPreferences, id: String): Double = nudge(prefs, id)

    fun nudge(prefs: SharedPreferences, id: String, by: Double) {
        val total = nudge(prefs, id) + by
        prefs.edit().putFloat(nudgeKey(prefs, id), total.toFloat()).putBoolean(handKey(prefs, id), isHand(total)).apply()
    }

    fun clearNudge(prefs: SharedPreferences, id: String): Double {
        val was = nudge(prefs, id)
        prefs.edit().putFloat(nudgeKey(prefs, id), 0f).putBoolean(handKey(prefs, id), false).apply()
        return was
    }

    fun isHand(total: Double) = kotlin.math.abs(Math.round(total * 100) / 100.0) > 1.0

    fun shift(ctl: io.github.pedrubik2000.kumapie.player.SceneController, prefs: SharedPreferences, by: Double) {
        ctl.shift(by)
        nudge(prefs, ctl.episode.id, by)
    }

    fun reset(ctl: io.github.pedrubik2000.kumapie.player.SceneController, prefs: SharedPreferences) {
        ctl.shift(-clearNudge(prefs, ctl.episode.id))
    }

    fun fileKey(id: String) = "alone_file_" + Addons.titleOf(StreamedEpisode.addonId(id))

    fun episodeNumber(id: String) = id.split(':').takeIf { it.size >= 3 }?.last()?.toIntOrNull()

    fun ownOffset(all: Map<String, *>, id: String, file: String): Double? =
        (all[offKey(id, file)] as? Number)?.toFloat()?.takeIf { it != 0f || isTrue(all[offKey(id, file) + FIT]) }?.toDouble()

    fun startOffset(all: Map<String, *>, id: String, file: String): Double {
        ownOffset(all, id, file)?.let { return it }
        val bare = StreamedEpisode.addonId(id)
        if (bare.count { it == ':' } < 2 || file.isEmpty()) return 0.0
        val episode = episodeNumber(bare) ?: return 0.0
        val show = bare.substringBeforeLast(':')
        return all.entries.mapNotNull { (k, v) ->
            val rest = k.removePrefix("alone_off_$show:").takeIf { it != k } ?: return@mapNotNull null
            val n = rest.substringBefore('|').toIntOrNull() ?: return@mapNotNull null
            if (n == episode || v !is Number || shape(rest.substringAfter('|', "")) != shape(file)) return@mapNotNull null
            if (v.toFloat() == 0f && !isTrue(all[k + FIT])) null else n to v.toDouble()
        }.minWithOrNull(compareBy({ kotlin.math.abs(it.first - episode) }, { it.first }))?.second ?: 0.0
    }

    private fun shape(file: String) = file.replace(CHECKSUM, "").filterNot(Char::isDigit)

    companion object : FitKeys()
}

class Fitter(private val prefs: SharedPreferences, val id: String, private val file: String, keepsPlace: Boolean, val live: LiveLines) {
    val startNudge: Double
    val lent: Boolean
    val borrowed: Boolean
    var built: Double? = null

    @Volatile private var closed = false
    @Volatile private var seeded = false
    private val indexDone = CompletableDeferred<Job?>()

    init {
        FitKeys.cleanOffsets(prefs)
        if (keepsPlace) prefs.edit().putString(FitKeys.fileKey(id), file).apply()
        startNudge = FitKeys.nudge(prefs, id)
        lent = FitKeys.ownOffset(prefs.all, id, file) == null
        val start = FitKeys.startOffset(prefs.all, id, file)
        borrowed = lent && start != 0.0
        live.offset = start + startNudge
        live.guess = live.offset
        live.hand = { FitKeys.handed(prefs, id) }
    }

    fun close() {
        closed = true
    }

    val settled get() = FitKeys.isTrue(prefs.all[FitKeys.offKey(id, file) + FIT]) || FitKeys.handed(prefs, id)

    fun start(scope: CoroutineScope, video: String, refit: Boolean = true, resolve: suspend (String) -> String? = { it }, onIndex: suspend (MkvIndex.Index) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            val url = resolve(video) ?: run { indexDone.complete(null); return@launch }
            val index = MkvIndex.read(url)
            live.japaneseRefs = index.japanese
            if (refit || !settled) live.seed(index.starts)
            onIndex(index)
            val ahead = index.ahead?.takeIf { !settled && !closed }?.let { a ->
                launch { MkvAhead.run(url, a, live::addAhead) { closed || live.fitted != null || live.noLines || !isActive } }
            }
            seeded = index.starts.isNotEmpty()
            indexDone.complete(ahead)
        }
    }

    suspend fun waitForFit(torrent: Boolean = false): Boolean {
        val cap = FitKeys.fitWait(!lent, borrowed, true)
        if (cap == 0L) return true
        withTimeoutOrNull(if (torrent) TORRENT_WAIT else cap) {
            val reading = withTimeoutOrNull(if (torrent) TORRENT_WAIT else INDEX_WAIT) { indexDone.await() }
            if (reading == null) { if (seeded) withTimeoutOrNull(LANDING) { while (live.fitted == null) delay(50) }; return@withTimeoutOrNull }
            live.waitingFit = true
            try {
                while (live.fitted == null && reading.isActive && !live.noLines) delay(100)
                withTimeoutOrNull(LANDING) { while (live.fitted == null && !live.noLines) delay(50) }
            } finally { live.waitingFit = false }
        }
        return live.fitted != null
    }

    fun save() {
        if (lent && live.fitted == null) return
        prefs.edit().putFloat(FitKeys.offKey(id, file), (built ?: (live.offset - startNudge)).toFloat())
            .apply { if (live.fitted != null) putBoolean(FitKeys.offKey(id, file) + FIT, true) }.apply()
    }
}
