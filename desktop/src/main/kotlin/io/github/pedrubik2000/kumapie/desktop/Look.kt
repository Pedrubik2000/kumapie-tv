package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.blur
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

object Look {
    val ink = Color(0xFFF2F2EF)
    val muted = Color(0xFF8D8D88)
    val accent get() = Colors.accent

    fun apply() {
        Colors.background = Color.Black
        Colors.text = ink
        Colors.dim = muted
        Colors.surface = ink.copy(alpha = 0.06f)
        Colors.accent = io.github.pedrubik2000.kumapie.ui.accentPreset(io.github.pedrubik2000.kumapie.data.Settings(prefsContext).accent).color
        Colors.picked = ink
    }

    val body = TextStyle(fontFamily = LookFonts.ui, color = ink, fontSize = 14.sp)
    val mono = TextStyle(fontFamily = LookFonts.mono, color = muted, fontSize = 12.sp)
    fun caps(size: TextUnit = 11.sp, color: Color = muted, button: Boolean = false) = TextStyle(fontFamily = LookFonts.caps, color = color,
        fontSize = size, fontWeight = if (button) FontWeight.Medium else FontWeight.Normal, letterSpacing = if (button) 0.08.em else 0.14.em)
    fun mincho(size: TextUnit, color: Color = ink) = TextStyle(fontFamily = LookFonts.jpBig, color = color, fontSize = size, fontWeight = FontWeight.Bold)
}

@Composable
fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1) =
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines)

@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Look.muted, size: TextUnit = 11.sp) = Line(text.uppercase(), Look.caps(size, color), modifier)

@Composable
fun Modifier.clicks(onClick: () -> Unit): Modifier = pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)

@Composable
fun Button(label: String, modifier: Modifier = Modifier, primary: Boolean = false, icon: String? = null, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val over by hover.collectIsHoveredAsState()
    val fill = when { primary -> Look.accent; over -> block(20); else -> block(14) }
    Row(modifier.hoverable(hover).clicks(onClick).background(fill).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val ink = if (primary) Color.Black else Look.ink
        icon?.let { BasicText(it, style = Look.caps(12.sp, ink, true)) }
        BasicText(label.uppercase(), style = Look.caps(12.sp, ink, true))
    }
}

@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) = Box(modifier.height(3.dp).background(block(12)).drawBehind {
    drawRect(Look.accent, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height))
})

enum class Tab(private val text: () -> String, val icon: String) {
    HOME({ tr("Home") }, "⌂"), LIBRARY({ tr("Library") }, "▦"), DISCOVER({ tr("Discover") }, "◇"), REVIEW({ tr("Review") }, "↻"), STATS({ tr("Stats") }, "▤"), SETTINGS({ tr("Settings") }, "≡");
    val label get() = text()
}

@Composable
fun Rail(current: Tab?, onTab: (Tab) -> Unit) {
    Column(Modifier.width(76.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Tab.entries.filter { it != Tab.REVIEW || !CardsTo.anki }.forEach { t ->
            val on = t == current
            Column(Modifier.fillMaxWidth().clicks { onTab(t) }.drawBehind { if (on) drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }
                .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(t.icon, style = TextStyle(color = if (on) Look.accent else Look.muted, fontSize = 18.sp))
                Caps(if (t == Tab.REVIEW && dueNow > 0) "${t.label} $dueNow" else t.label, Modifier.padding(top = 4.dp), if (on) Look.accent else Look.muted, 9.sp)
            }
        }
    }
}

fun Modifier.fadeLeftAndDown(): Modifier = drawWithContent {
    drawContent()
    drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.5f), 0.8f to Color.Transparent))
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black))
}

private fun <V> lru(max: Int): MutableMap<String, V> = java.util.Collections.synchronizedMap(object : LinkedHashMap<String, V>(max, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>) = size > max
})

private val images = lru<ImageBitmap>(80)

@Composable
fun UrlImage(path: String, modifier: Modifier, alignment: Alignment = Alignment.Center, fallback: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    val bitmap by produceState(images[path], path) {
        value = images[path]
        if (value == null && path.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = URI(path).toURL().readBytes()
                org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap().also { images[path] = it }
            }.getOrNull()
        }
    }
    Box(modifier.background(block(6))) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), alignment = alignment, contentScale = ContentScale.Crop) } ?: fallback()
    }
}

private val prefsContext = android.content.Context()

class ShowArt(val banner: String, val logo: String?)

@Composable
fun showArt(s: io.github.pedrubik2000.kumapie.data.Show, api: io.github.pedrubik2000.kumapie.data.Discovery, fallback: String): ShowArt {
    val key = s.id
    val c = prefsContext
    val chosen = remember(key, pictureVersion) { io.github.pedrubik2000.kumapie.data.Backdrops.chosen(c, key) }
    if (!key.startsWith("kitsu:")) return ShowArt(chosen ?: fallback, null)
    var banner by remember(key, pictureVersion) { mutableStateOf(io.github.pedrubik2000.kumapie.data.Logos.backdrop(c, key) ?: io.github.pedrubik2000.kumapie.data.Backdrops.saved(c, key)) }
    var logo by remember(key) { mutableStateOf(io.github.pedrubik2000.kumapie.data.Logos.tmdbSaved(c, key) ?: io.github.pedrubik2000.kumapie.data.Logos.saved(c, key)?.ifEmpty { null }) }
    androidx.compose.runtime.LaunchedEffect(key, pictureVersion) {
        if (banner != null && io.github.pedrubik2000.kumapie.data.Logos.settled(c, key)) return@LaunchedEffect
        val type = if (s.episodes.singleOrNull()?.id == s.id) "movie" else "series"
        logo = io.github.pedrubik2000.kumapie.data.Logos.lookup(c, key) { api.discoverMeta(type, key) }
        banner = io.github.pedrubik2000.kumapie.data.Logos.backdrop(c, key) ?: io.github.pedrubik2000.kumapie.data.Backdrops.get(c, api, type, key) ?: banner
    }
    return ShowArt(chosen ?: banner ?: fallback, logo)
}

private val logos = lru<ImageBitmap>(30)

private fun logoBitmap(bytes: ByteArray): ImageBitmap? {
    val img = javax.imageio.ImageIO.read(bytes.inputStream()) ?: return null
    val w = img.width
    val h = img.height
    val px = img.getRGB(0, 0, w, h, null, 0, w)
    val (cut, cw, ch) = io.github.pedrubik2000.kumapie.ui.crop(if (io.github.pedrubik2000.kumapie.ui.isDarkMono(px)) io.github.pedrubik2000.kumapie.ui.asMask(px) else px, w, h) ?: return null
    return java.awt.image.BufferedImage(cw, ch, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, cw, ch, cut, 0, cw) }.toComposeImageBitmap()
}

@Composable
fun LogoOr(logo: String?, modifier: Modifier, title: @Composable () -> Unit) {
    val url = logo?.replace("/t/p/original/", "/t/p/w500/").orEmpty()
    val bitmap by produceState(logos[url], url) {
        if (value == null && url.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { logoBitmap(URI(url).toURL().readBytes())?.also { logos[url] = it } }.getOrNull()
        }
    }
    bitmap?.let { Image(it, null, modifier, alignment = Alignment.BottomStart, contentScale = ContentScale.Fit) } ?: title()
}

object NoSpoilers {
    private val settings = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context())
    var on by mutableStateOf(settings.blurUnwatched)
        private set
    fun flip() { on = !on; settings.blurUnwatched = on }
    fun hides(watched: Boolean, started: Boolean) = on && !watched && !started
}

fun Modifier.spoiler(hide: Boolean): Modifier = if (hide) blur(16.dp) else this

@Composable
fun SpoilerSwitch() {
    val on = NoSpoilers.on
    Row(Modifier.clicks(NoSpoilers::flip).background(if (on) block(14) else Color.Transparent).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(if (on) "●" else "○", style = Look.mono.copy(color = if (on) Look.accent else Look.muted, fontSize = 11.sp))
        BasicText(if (on) tr("NO SPOILERS · ON") else tr("NO SPOILERS · OFF"), style = Look.caps(11.sp, if (on) Look.ink else Look.muted, true))
    }
}

@Composable
fun Tag(text: String, fill: Color, modifier: Modifier = Modifier, ink: Color = Color.Black) =
    BasicText(text, modifier.background(fill).padding(horizontal = 5.dp, vertical = 1.dp), Look.mono.copy(color = ink, fontSize = 11.sp))


@Composable
fun DragRow(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = androidx.compose.foundation.gestures.rememberDraggableState { state.dispatchRawDelta(-it) }
    androidx.compose.foundation.lazy.LazyRow(Modifier.draggable(drag, androidx.compose.foundation.gestures.Orientation.Horizontal), state,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}
