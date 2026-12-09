package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.pxOrElse
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Logos
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private class Tier(val name: String, val w: Int, val h: Int)

private const val ANY = Int.MAX_VALUE / 10

private class Sizes(val pattern: Regex, val tiers: List<Tier>)

private val SIZES = listOf(
    Sizes(Regex("(/media/anime/cover/)(small|medium|large)(/)"), listOf(Tier("small", 100, 142), Tier("medium", 230, 327), Tier("large", 460, 654))),
    Sizes(Regex("(/poster_images/\\d+/)(tiny|small|medium|large|original)(\\.)"),
        listOf(Tier("tiny", 110, 156), Tier("small", 284, 402), Tier("medium", 390, 554), Tier("large", 550, 780), Tier("original", ANY, ANY))),
    Sizes(Regex("(/cover_images/\\d+/)(tiny|small|large|original)(\\.)"), listOf(Tier("tiny", 840, 200), Tier("small", 1680, 400), Tier("large", 3360, 800), Tier("original", ANY, ANY))),
    Sizes(Regex("(image\\.tmdb\\.org/t/p/)(original|w\\d+)(/)"),
        listOf(185, 300, 342, 500, 780, 1280).map { Tier("w$it", it, ANY) } + Tier("original", ANY, ANY)),
)

fun fitPicture(url: String, w: Int, h: Int): String {
    if (w <= 0) return url
    for (s in SIZES) {
        val at = s.pattern.find(url)?.groups?.get(2) ?: continue
        val now = s.tiers.indexOfFirst { it.name == at.value }
        val name = s.tiers.take(now + 1).firstOrNull { it.w * 10 >= w * 9 && it.h * 10 >= h * 9 }?.name ?: return url
        return url.replaceRange(at.range, name)
    }
    return url
}

private object FitSize : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed()
        val fitted = fitPicture(url, chain.size.width.pxOrElse { 0 }, chain.size.height.pxOrElse { 0 })
        if (fitted == url) return chain.proceed()
        val small = chain.withRequest(chain.request.newBuilder().data(fitted).build()).proceed()
        return if (small is ErrorResult) chain.proceed() else small
    }
}

private const val PICTURE_CACHE_BYTES = 64L * 1024 * 1024

fun installPictures() = SingletonImageLoader.setSafe { context ->
    ImageLoader.Builder(context).components { add(FitSize) }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(PICTURE_CACHE_BYTES).build() }.build()
}

private fun classicJobs(context: Context, d: HomeData, card: Pair<Int, Int>, poster: Pair<Int, Int>) =
    d.going.map { (s, _) -> (Backdrops.saved(context, s.id) ?: s.poster) to card } + (d.watching + d.planning).map { it.cover to poster } +
        d.library.flatMap { it.second }.map { it.poster to poster }

internal suspend fun prepareHome(context: Context, d: HomeData, api: Discovery, classic: Boolean = false) {
    val px = context.resources.displayMetrics.density
    fun box(dpW: Int, ratio: Float) = (dpW * px).roundToInt().let { it to (it / ratio).roundToInt() }
    val poster = box(POSTER_W.value.roundToInt(), 2f / 3f)
    val wide = box(WIDE_W.value.roundToInt(), 16f / 9f)
    val banners = d.going.map { it.first.poster to poster }
    val jobs = if (classic) classicJobs(context, d, box(220, 16f / 9f), box(110, 2f / 3f)) else banners + ((d.watching + d.planning).map { it.cover } + d.library.flatMap { it.second }.map { it.poster }).map { it to poster }
    val loader = SingletonImageLoader.get(context)
    for ((url, size) in jobs.filter { it.first.startsWith("http") }.distinctBy { it.first }) {
        loader.execute(ImageRequest.Builder(context).data(url).size(size.first, size.second)
            .scale(Scale.FILL).precision(Precision.INEXACT).build())
    }
    prepareLogos(context, d, api) { url ->
        loader.execute(ImageRequest.Builder(context).data(url).size(wide.first, wide.second).scale(Scale.FILL).precision(Precision.INEXACT).build())
    }
}

internal fun prefetchBox(context: Context, key: String) {
    val url = Backdrops.chosen(context, key) ?: Logos.backdrop(context, key) ?: Backdrops.saved(context, key) ?: return
    val w = (WIDE_W.value * context.resources.displayMetrics.density).roundToInt()
    SingletonImageLoader.get(context).enqueue(ImageRequest.Builder(context).data(url).size(w, (w * 9f / 16f).roundToInt())
        .scale(Scale.FILL).precision(Precision.INEXACT).build())
}

private const val LOGOS_AHEAD = 40
private const val LOGOS_DECODED = 12
private const val HOME_SETTLE_MS = 2000L

private suspend fun prepareLogos(context: Context, d: HomeData, api: Discovery, wide: suspend (String) -> Unit) {
    val first = listOfNotNull(d.pick?.let { it.key to "series" }) + d.going.map { (s, e) -> s.id to if (e.id == s.id) "movie" else "series" }
    val rows = listOf(d.watching.map { "kitsu:${it.kitsuId}" to "series" }, d.planning.map { "kitsu:${it.kitsuId}" to "series" }) +
        d.library.map { (_, shows) -> shows.map { it.id to "series" } }
    val later = (0 until (rows.maxOfOrNull { it.size } ?: 0)).flatMap { i -> rows.mapNotNull { it.getOrNull(i) } }
    val asks = (first + later).filter { it.first.startsWith("kitsu:") && it.first.length > "kitsu:".length }.distinctBy { it.first }.take(LOGOS_AHEAD)
    val settleAt = asks.indexOfFirst { it !in first }
    var decoded = 0
    for ((i, ask) in asks.withIndex()) {
        val (key, type) = ask
        if (i == settleAt) delay(HOME_SETTLE_MS)
        val url = Logos.lookup(context, key) { api.discoverMeta(type, key) }
        if (decoded >= LOGOS_DECODED) continue
        decoded++
        url?.let { logoPic(context, it) }
        (Backdrops.chosen(context, key) ?: Logos.backdrop(context, key) ?: Backdrops.saved(context, key))?.let { wide(it) }
    }
}
