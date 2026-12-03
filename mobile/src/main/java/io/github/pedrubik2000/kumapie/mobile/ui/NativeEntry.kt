package io.github.pedrubik2000.kumapie.mobile.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.GlossaryHtml
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kumahub.glossary.GlossaryTree
import kumahub.glossary.GlossaryTree.Block
import org.json.JSONObject
import java.net.URLDecoder

/** The AI box's state: the voted sense, "loading", or why there is none ([failed]: the PC did not answer). */
internal class Ai(val sense: JSONObject? = null, val loading: Boolean = false, val failed: Boolean = false)

/** The first [OPEN_FIRST] dictionary cards are open the first time; after that each stays as it was left. */
internal const val OPEN_FIRST = 2

private class Ctx(val library: Library, val lang: Lang, val dict: String, val onOpen: (String) -> Unit, val onTapText: (String, Int) -> Unit)

private const val BASE = 15f

/**
 * The headword's dictionaries as native cards ("A · Compact list"): a block per dictionary, closed = name + first
 * meaning on one line, open = its whole glossary ([GlossaryTree]). The AI box and a picture dictionary's first picture
 * go on top. Scrolls inside [height] (less when the content is shorter).
 */
@Composable
internal fun NativeEntry(library: Library, lang: Lang, hw: Headword, group: String?, ai: Ai?, modifier: Modifier, height: Int,
                         onOpen: (String) -> Unit, onTapText: (String, Int) -> Unit) {
    val prefs = library.settings.prefs
    val entries = remember(hw) {
        val byDict = LinkedHashMap<String, MutableList<List<Block>>>()
        val seen = HashSet<String>()
        for (t in hw.terms) for (g in t.glossaries) if (seen.add(g.dict + " " + g.raw)) byDict.getOrPut(g.dict) { ArrayList() } += GlossaryTree.parse(g.raw)
        byDict.entries.toList()
    }
    val picture = remember(entries) {
        entries.filter { library.yomitan.groupOf(lang, it.key) == GlossaryHtml.PICTURES }
            .firstNotNullOfOrNull { e -> e.value.firstNotNullOfOrNull { bs -> bs.firstNotNullOfOrNull(::picture) }?.let { e.key to it } }
    }
    var whole by remember(hw) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().heightIn(max = height.dp).verticalScroll(remember(hw) { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ai?.let { AiBox(it) }
        picture?.let { (dict, img) ->
            DictImage(Ctx(library, lang, dict, onOpen, onTapText), img, Modifier.align(Alignment.CenterHorizontally).clickable { whole = !whole }
                .let { if (whole) it else it.heightIn(max = 240.dp) }, full = whole)
        }
        entries.forEachIndexed { i, (dict, items) ->
            val grp = library.yomitan.groupOf(lang, dict)
            if (group != null && grp != group) return@forEachIndexed
            var open by remember(hw, dict) { mutableStateOf(prefs.getBoolean("popup_open_$dict", i < OPEN_FIRST)) }
            val ctx = Ctx(library, lang, dict, onOpen, onTapText)
            Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().clickable { open = !open; prefs.edit().putBoolean("popup_open_$dict", open).apply() },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(shortDictName(dict).uppercase(), color = Colors.dim, fontSize = 11.sp, letterSpacing = 1.sp, fontFamily = LookFonts.mono)
                    if (open) { if (grp.isNotBlank()) Text(grp.uppercase(), color = Colors.dim.copy(alpha = .6f), fontSize = 11.sp, fontFamily = LookFonts.mono) }
                    else Text(closedLine(items), color = Colors.dim, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                if (open) Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { bs -> Column { bs.forEach { BlockView(it, ctx, false) } } }
                }
            }
        }
    }
}

@Composable
private fun AiBox(ai: Ai) {
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        val s = ai.sense
        when {
            ai.loading -> Text(tr("AI: picking the meaning in this line…"), color = Colors.dim, fontSize = 14.sp)
            ai.failed -> Text(tr("AI: couldn't ask the PC."), color = Colors.dim, fontSize = 14.sp)
            s == null -> Text(tr("AI: no clear meaning in this line."), color = Colors.dim, fontSize = 14.sp)
            else -> {
                Text("✓ " + s.optString("es"), color = Colors.text, fontSize = 15.sp)
                Text(s.optString("ja"), color = Colors.text, fontSize = 15.sp)
                s.optJSONArray("ex")?.let { a -> (0 until minOf(2, a.length())).forEach { Text(a.optString(it), color = Colors.dim, fontSize = 14.sp) } }
            }
        }
    }
}

@Composable
private fun BlockView(b: Block, c: Ctx, small: Boolean) {
    when (b) {
        is GlossaryTree.Para -> ParaView(b, c, small)
        is GlossaryTree.Box -> {
            var open by remember(b) { mutableStateOf(b.open || b.summary == null) } // no title = nothing to open it with
            val sm = small || b.role == "attribution"
            Column(Modifier.padding(vertical = if (b.summary != null) 2.dp else 0.dp)) {
                b.summary?.let { s -> Row(Modifier.clickable { open = !open }) { Text(if (open) "▾ " else "▸ ", color = Colors.dim, fontSize = 13.sp); ParaView(s, c, true, tap = false) } }
                if (open) b.blocks.forEach { BlockView(it, c, sm) }
            }
        }
        is GlossaryTree.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            b.items.forEachIndexed { i, it ->
                Row {
                    Text(it.marker ?: if (b.ordered) "${i + 1}." else "•", color = Colors.dim, fontSize = BASE.sp, modifier = Modifier.padding(end = 6.dp))
                    Column(Modifier.weight(1f)) { it.blocks.forEach { x -> BlockView(x, c, small) } }
                }
            }
        }
        is GlossaryTree.Table -> Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            // ponytail: rowSpan is ignored; a cell spanning columns takes that much width.
            b.rows.forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                r.forEach { cell -> Column(Modifier.weight(cell.colSpan.toFloat()).background(block(if (cell.header) 10 else 5)).padding(4.dp)) { cell.blocks.forEach { BlockView(it, c, small) } } }
            } }
        }
    }
}

/** Text runs flow in one [Text]; a picture breaks the paragraph (ponytail: a picture in the middle of a line sits on its own line). */
@Composable
private fun ParaView(p: GlossaryTree.Para, c: Ctx, small: Boolean, tap: Boolean = true) {
    var run = ArrayList<GlossaryTree.Inline>()
    for (i in p.inlines) {
        if (i is GlossaryTree.Img && !i.em) { if (run.isNotEmpty()) Run(run, c, small, tap); run = ArrayList(); DictImage(c, i, Modifier) } else run += i
    }
    if (run.isNotEmpty()) Run(run, c, small, tap)
}

/** [tap] false: a fold's title, whose tap opens the fold instead of looking a word up. */
@Composable
private fun Run(inlines: List<GlossaryTree.Inline>, c: Ctx, small: Boolean, tap: Boolean) {
    val cc by rememberUpdatedState(c)
    val fs = if (small) 12f else BASE
    val (text, rubies, inline) = remember(inlines, fs) {
        val rubies = ArrayList<Triple<Int, Int, String>>()
        val inline = HashMap<String, InlineTextContent>()
        val text = buildAnnotatedString {
            for (i in inlines) when (i) {
                is GlossaryTree.Text -> {
                    val s = length
                    val deco = listOfNotNull(TextDecoration.LineThrough.takeIf { i.strike }, TextDecoration.Underline.takeIf { i.underline }).let { TextDecoration.combine(it) }
                    withStyle(SpanStyle(fontWeight = if (i.bold) FontWeight.Bold else null, fontStyle = if (i.italic) FontStyle.Italic else null,
                        fontSize = (fs * i.size).sp, textDecoration = deco, color = if (i.link != null) Colors.accent else androidx.compose.ui.graphics.Color.Unspecified)) { append(i.text) }
                    i.link?.let { addStringAnnotation("link", it, s, length) }
                    i.reading?.let { rubies += Triple(s, length, it) }
                }
                is GlossaryTree.Tag -> withStyle(SpanStyle(background = block(14), fontSize = (fs * .75f).sp, color = Colors.dim)) { append(" ${i.text} ") }.also { append(" ") }
                GlossaryTree.Break -> append("\n")
                is GlossaryTree.Img -> {
                    val key = "img${inline.size}"
                    inline[key] = InlineTextContent(Placeholder((i.width ?: 1.0).em, (i.height ?: i.width ?: 1.0).em, PlaceholderVerticalAlign.TextCenter)) { DictImage(c, i, Modifier) }
                    appendInlineContent(key, "￼")
                }
            }
        }
        Triple(text, rubies, inline)
    }
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    // Furigana is drawn over the base text from its layout, so the text a tap reads stays the base only.
    Text(text, color = if (small) Colors.dim else Colors.text, fontSize = fs.sp, inlineContent = inline, onTextLayout = { layout = it },
        style = if (rubies.isEmpty()) TextStyle(fontFamily = LookFonts.ui) else TextStyle(fontFamily = LookFonts.ui, lineHeight = (fs * 1.9f).sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.None)),
        modifier = Modifier.fillMaxWidth()
            .drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                rubies.forEach { (s, e, r) ->
                    // a base that wraps: the reading is split over its lines by how many base characters each holds
                    val first = l.getLineForOffset(s); val last = l.getLineForOffset(e - 1)
                    var used = 0
                    for (k in first..last) {
                        val a0 = maxOf(s, l.getLineStart(k)); val z0 = minOf(e, l.getLineEnd(k, visibleEnd = true))
                        if (z0 <= a0) continue
                        val take = if (k == last) r.length - used else (r.length * (z0 - s) / (e - s) - used).coerceIn(0, r.length - used)
                        val part = r.substring(used, used + take); used += take
                        if (part.isEmpty()) continue
                        val a = l.getBoundingBox(a0); val z = l.getBoundingBox(z0 - 1)
                        val m = measurer.measure(part, TextStyle(fontSize = (fs * .5f).sp, color = Colors.dim))
                        drawText(m, topLeft = Offset((a.left + z.right) / 2f - m.size.width / 2f, a.top))
                    }
                }
            }
            .let { m -> if (!tap) m else m.pointerInput(text) {
                detectTapGestures { pos ->
                    val l = layout ?: return@detectTapGestures
                    var at = l.getOffsetForPosition(pos)
                    // the caret sits before or after the tapped character: take the character under the finger
                    if (at > 0 && (at >= text.length || l.getLineForOffset(at) != l.getLineForVerticalPosition(pos.y) || pos.x < l.getBoundingBox(at).left)) at -= 1
                    text.getStringAnnotations("link", at, at + 1).firstOrNull()?.let { a -> linkWord(a.item)?.let { cc.onOpen(it); return@detectTapGestures } }
                    val ch = text.text.getOrNull(at)
                    if (ch != null && (ch in '぀'..'ヿ' || ch in '㐀'..'鿿')) cc.onTapText(text.text, at)
                }
            } })
}

/** An entry link ("?query=word&primary_reading=..."), or a form-of target (the word); web links open nothing. */
private fun linkWord(l: String): String? = when {
    l.startsWith("http") -> null
    l.startsWith("?query=") -> runCatching { URLDecoder.decode(l.substringAfter("?query=").substringBefore('&'), "UTF-8") }.getOrNull()
    else -> l.trim().ifBlank { null }
}

/**
 * The dictionary's picture from its folder, decoded off the main thread and sampled down to about a screen's width.
 * Sized like the WebView did: the dictionary's width (else the picture's pixels) as dp, within the column; [full]:
 * the column's whole width. ponytail: svg has no decoder here (shows nothing); no cache, add an LruCache if reopening
 * cards gets slow.
 */
@Composable
private fun DictImage(c: Ctx, img: GlossaryTree.Img, modifier: Modifier, full: Boolean = false) {
    val bmp by produceState<ImageBitmap?>(null, c.dict, img.path) {
        value = withContext(Dispatchers.IO) {
            c.library.yomitan.media(c.lang, c.dict, img.path)?.let { b -> runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(b, 0, b.size, o)
                o.inSampleSize = 1; while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 1440) o.inSampleSize *= 2
                o.inJustDecodeBounds = false
                BitmapFactory.decodeByteArray(b, 0, b.size, o)?.asImageBitmap()
            }.getOrNull() }
        }
    }
    bmp?.let {
        val m = when {
            img.em -> modifier.fillMaxSize() // a letter drawn as an image: fills its placeholder in the line
            full -> modifier.fillMaxWidth().aspectRatio(it.width / it.height.toFloat())
            else -> modifier.widthIn(max = (img.width ?: it.width.toDouble()).dp).fillMaxWidth().aspectRatio(it.width / it.height.toFloat())
        }
        Image(it, img.title, m, contentScale = ContentScale.Fit)
    }
}

/** The first picture in a glossary that is not a letter drawn as an image (EPWING gaiji: sized in em). */
private fun picture(b: Block): GlossaryTree.Img? = when (b) {
    is GlossaryTree.Para -> b.inlines.filterIsInstance<GlossaryTree.Img>().firstOrNull { !it.em }
    is GlossaryTree.Box -> b.blocks.firstNotNullOfOrNull(::picture)
    is GlossaryTree.ListBlock -> b.items.firstNotNullOfOrNull { i -> i.blocks.firstNotNullOfOrNull(::picture) }
    is GlossaryTree.Table -> b.rows.firstNotNullOfOrNull { r -> r.firstNotNullOfOrNull { c -> c.blocks.firstNotNullOfOrNull(::picture) } }
}

/** What a closed card shows: the first line with a Latin letter (the meaning, not the headword/reading line), else the first line. */
private fun closedLine(items: List<List<Block>>): String {
    val lines = items.flatMap { bs -> bs.flatMap(::texts) }
    return (lines.firstOrNull { l -> l.any { it in 'a'..'z' || it in 'A'..'Z' } } ?: lines.firstOrNull()).orEmpty()
}

private fun texts(b: Block): List<String> = when (b) {
    is GlossaryTree.Para -> b.text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    is GlossaryTree.Box -> b.blocks.flatMap(::texts)
    is GlossaryTree.ListBlock -> b.items.flatMap { i -> i.blocks.flatMap(::texts) }
    is GlossaryTree.Table -> b.rows.flatMap { r -> r.flatMap { c -> c.blocks.flatMap(::texts) } }
}
