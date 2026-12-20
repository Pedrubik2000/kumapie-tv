package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Playing
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.Jiten
import io.github.pedrubik2000.kumapie.lang.JitenApi
import io.github.pedrubik2000.kumapie.lang.JitenHttp
import io.github.pedrubik2000.kumapie.lang.JitenPaced
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import io.github.pedrubik2000.kumapie.lang.JitenStore
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.LIMIT_MAX
import io.github.pedrubik2000.kumapie.ui.limitLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val queue by lazy {
    val context = Context()
    val prefs = Settings(context).prefs
    Jiten.appVersion = PcUpdate.running ?: "desktop"
    JitenQueue(JitenStore(File(context.filesDir, "jiten.json")), JitenApi(JitenPaced(JitenHttp)),
        resolve = { AniList.idOfKitsu(it, prefs) }, idle = { !Playing.on })
}

@Composable
internal fun titleLevels(items: List<Mine>, ids: List<String>, enabled: Boolean): (String) -> TitleDifficulty? {
    if (!enabled) return { null }
    val ready by produceState<JitenQueue?>(null, items, ids) {
        value = withContext(Dispatchers.IO) {
            queue.apply {
                know(items.filter { it.kitsuId.isNotEmpty() }.associate { it.kitsuId to it.anilistId })
                ask(ids)
            }
        }
    }
    val q = ready ?: return { null }
    LaunchedEffect(q) { withContext(Dispatchers.IO) { q.run() } }
    val results by q.results.collectAsState()
    return { results[it] ?: q.cached(it) }
}

internal fun withinLimit(level: TitleDifficulty?, limit: Int) = limit == 0 || level == null || level.band < limit

@Composable
internal fun Difficulty(limit: Int, pick: (Int) -> Unit) {
    DropPick(tr("Difficulty"), limit.takeIf { it > 0 }?.let(::limitLabel),
        (0..LIMIT_MAX).map { limitLabel(it) to { pick(it) } })
}

internal var Settings.browseLimit: Int
    get() = prefs.getInt("discover_limit", 0).coerceIn(0, LIMIT_MAX)
    set(v) = prefs.edit().putInt("discover_limit", v).apply()
