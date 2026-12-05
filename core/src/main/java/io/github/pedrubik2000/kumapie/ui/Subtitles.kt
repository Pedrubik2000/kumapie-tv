package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Line
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.SubtitleStyle
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker

/** Subtitle sizes to try, largest first; English is set at the style's share of the German. */
private val SIZES = listOf(34, 31, 28, 25, 22, 20, 18)

/**
 * While playing: the line being said. Paused: every line of the scene (the current one bright), then the
 * English as one block. The largest size that fits is used: a third of the screen while playing, two thirds
 * while paused (the video is stopped then), the smallest size if nothing fits.
 * Unknown words red, due words green.
 *
 * With the word picker open: every line of the scene, German readable (whatever the subtitle mode), the
 * picker's line bright and its word highlighted; [onAnchor] gets that word's place on screen.
 *
 * Touch (phone/tablet): [onTap] hears a tapped word as [SubtitleTap.Word] (only while the German is readable)
 * and any other tap on the subtitle box as [SubtitleTap.Box]. Without it (the TV) taps do nothing.
 */
@Composable
fun Subtitles(ctl: SceneController, picker: WordPicker, onAnchor: (Rect?) -> Unit, onTap: ((SubtitleTap) -> Unit)? = null,
              /** The anchor's top is the subtitle box's: the card above it covers no line (the TV, user 2026-10-14). */
              aboveBox: Boolean = false,
              /** A mouse over a word (the PC): the word and its screen rectangle, null when it leaves; only on a change. */
              onHover: ((SubtitleTap.Word?, Rect?) -> Unit)? = null,
              /** Long press and drag on paused subtitles: the selected text of one line (the personal dictionary, phone/tablet). */
              onSelect: ((String) -> Unit)? = null,
              bottomGap: androidx.compose.ui.unit.Dp = 40.dp,
              bare: Boolean = false,
              endShare: Float = 0f,
              lift: androidx.compose.ui.unit.Dp = 0.dp,
              marks: Map<String, Boolean> = emptyMap()) {
    // The position moves every 40 ms, the lines shown a few times a scene: read inside derivedStateOf, the subtitles
    // recompose (and measure their text) only when their lines change, not 25 times a second.
    val lines by remember(ctl, picker) { derivedStateOf { shown(ctl, picker) } }
    val shown = lines
    if (shown == null) {
        SideEffect { onAnchor(null) }
        return
    }
    val (german, english, current) = shown
    val picking = picker.isOpen
    val scene = ctl.scene
    val paused = !ctl.playing || picking
    val style = ctl.settings.subtitleStyle

    // The German as one text; remember where the picker's word starts and ends in it.
    var selectedRange: IntRange? = null
    // Where each word is in the German text, for taps: character range -> (line, segment).
    val wordRanges = mutableListOf<Pair<IntRange, SubtitleTap.Word>>()
    var pickTag: Pair<String, Color>? = null
    // Characters being selected in the German text (first touched, finger now).
    var selecting by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // A character's face before their name: one more character in the text (FACE), counted in every offset below.
    val faces = ctl.episode.portraits
    val germanText = buildAnnotatedString {
        german.forEachIndexed { i, cue ->
            if (i > 0) append('\n')
            val lineIndex = scene.cues.indexOf(cue)
            val selectedSeg = if (picking && lineIndex == picker.line && picker.seg < cue.segments.size) picker.seg else -1
            val start = length
            var at = start
            cue.segments.forEachIndexed { s, seg ->
                if (seg.word in faces) at++
                if (seg.word != null) wordRanges += (at until at + seg.text.length) to SubtitleTap.Word(lineIndex, s)
                at += seg.text.length
            }
            append(colored(cue, ctl.words, dim = paused && cue != current, selected = selectedSeg, faces = faces.keys, plain = ctl.plainWords, bare = bare, plainColor = plainColor(style.color)))
            if (selectedSeg >= 0) {
                if (bare && !ctl.plainWords) pickTag = tagOf(bareState(cue.segments[selectedSeg], ctl.words))
                val before = cue.segments.take(selectedSeg).sumOf { it.text.length } + cue.segments.take(selectedSeg + 1).count { it.word in faces }
                val len = cue.segments[selectedSeg].text.length
                selectedRange = (start + before) until (start + before + len)
            }
        }
        selecting?.let { (a, b) ->
            selectionOf(toAnnotatedString().text, a, b)?.let { addStyle(SpanStyle(color = Color.Black, background = Colors.text), it.first, it.last + 1) }
        }
    }
    val englishText = english.joinToString(" ") { it.text }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val range by rememberUpdatedState(selectedRange)
    val ranges by rememberUpdatedState(wordRanges.toList())
    val tapHandler by rememberUpdatedState(onTap)
    val hoverHandler by rememberUpdatedState(onHover)
    val selectHandler by rememberUpdatedState(onSelect)
    val textNow by rememberUpdatedState(germanText.text)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // All the scene's lines stay where they are while paused; a word card or playing would move them under the finger.
    val selectable by rememberUpdatedState(onSelect != null && paused && !picking)
    var boxTop by remember { mutableStateOf<Float?>(null) }
    fun anchored(r: Rect?): Rect? = if (aboveBox && r != null) boxTop?.let { Rect(r.left, it, r.right, it) } ?: r else r
    // Blurred only while it plays: paused (by you, at a scene's end or start) it is readable (user, 2026-10-11).
    val blurred by rememberUpdatedState(ctl.blurTarget && !paused)
    // As tall as the letters, a little wider: the gap to the name. Top of the picture: the face. Hidden while blurred.
    val faceContent = remember(faces) { faces.mapValues { (_, face) ->
        InlineTextContent(Placeholder(1.2.em, 1.05.em, PlaceholderVerticalAlign.Center)) {
            if (!blurred) Image(face, null, Modifier.fillMaxHeight().aspectRatio(1f).clip(CircleShape),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
    } }

    BoxWithConstraints(Modifier.fillMaxHeight().fillMaxWidth(1f - endShare)) {
        val padH = 28.dp
        val padV = 14.dp
        val bottom = bottomGap + lift + if (picking || lift > 0.dp) 0.dp else maxHeight * SubtitleStyle.LIFT[style.position]
        val boxWidth = minOf(maxWidth - 64.dp, 900.dp)
        // While picking, leave room above for the meaning box.
        val share = if (picking) (if (bare) 0.45f else 0.55f) else if (paused) 2f / 3f else 1f / 3f
        val budget = minOf(maxHeight * share - bottomGap, maxHeight * 0.9f - bottom) - padV * 2
        val (textWidth, budgetPx) = with(density) { (boxWidth - padH * 2).roundToPx() to budget.toPx() }
        // Japanese lines in the font picked in Settings (JapaneseFonts); other languages keep the system's.
        val fontName = ctl.settings.japaneseFont
        val jaFont = remember(ctl.lang, fontName) {
            if (ctl.lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) JapaneseFonts.family(fontName) else null
        }
        val jaLocale = if (ctl.lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) JapaneseFonts.LOCALE else null
        fun germanStyle(size: Int) = TextStyle(fontSize = size.sp, lineHeight = (size * 1.22f * SubtitleStyle.SPACING[style.spacing]).sp, textAlign = TextAlign.Center,
            fontFamily = jaFont, localeList = jaLocale, fontWeight = if (style.boldOn(bare)) FontWeight.Bold else null, lineBreak = PHRASES)
        fun englishStyle(size: Int) = TextStyle(fontSize = (size * style.english / 100f).sp,
            lineHeight = (size * style.english / 100f * 1.22f * SubtitleStyle.SPACING[style.spacing]).sp, textAlign = TextAlign.Center)
        val scaled = SIZES.map { (it * style.size / 100f).roundToInt() }
        val sizes = scaled + SIZES.filter { it < scaled.last() }
        val size = sizes.firstOrNull { s ->
            val limits = Constraints(maxWidth = textWidth)
            val g = if (germanText.isEmpty()) 0 else measurer.measure(germanText, germanStyle(s), constraints = limits).size.height
            val e = if (englishText.isEmpty()) 0 else measurer.measure(englishText, englishStyle(s), constraints = limits).size.height
            g + e + with(density) { 8.dp.toPx() } <= budgetPx
        } ?: SIZES.last()
        val strokePx = with(density) { style.borderDp(bare).dp.toPx() }
        if (bare) BottomShade()
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom).widthIn(max = boxWidth)
                .onGloballyPositioned { boxTop = it.boundsInRoot().top }
                .then(styleBox(style.boxIndex(bare)))
                .then(if (onTap == null) Modifier else Modifier.pointerInput(Unit) {
                    detectTapGestures { tapHandler?.invoke(SubtitleTap.Box) }
                })
                .padding(horizontal = padH, vertical = padV),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (germanText.isNotEmpty()) {
                // Blurred = each word drawn only as its soft coloured shadow. (Modifier.blur blurred the video
                // under it on phones, where the video is a SurfaceView behind the window.)
                // 20 dp so nothing can be read (9 dp still could, user 2026-10-11); a wide shadow is faint, so the same
                // layer is drawn four times to keep the colours strong.
                val shadow = if (blurred) shadowOnly(germanText, with(density) { 20.dp.toPx() }) else null
                Box(contentAlignment = Alignment.Center) {
                if (shadow != null) repeat(3) { Text(shadow, style = germanStyle(size), inlineContent = faceContent) }
                if (strokePx > 0f && shadow == null) Text(bareOutline(germanText), color = Color.Black, inlineContent = faceContent, modifier = Modifier.clearAndSetSemantics { },
                    style = germanStyle(size).copy(drawStyle = Stroke(strokePx, join = StrokeJoin.Round)))
                Text(shadow ?: germanText,
                    style = germanStyle(size).copy(shadow = if (shadow == null) textShadow(style.shadow) else null), color = plainColor(style.color),
                    onTextLayout = { layout = it }, inlineContent = faceContent,
                    modifier = Modifier
                        // The box moves when its size changes (opening the picker shrinks the text): report the
                        // word's place again whenever the text is placed, not only when the cursor moves.
                        .wordMarks({ layout }, { ranges }, scene, marks)
                        .onGloballyPositioned { coords = it; onAnchor(anchored(anchorOf(it, layout, range))) }
                        .then(if (onTap == null) Modifier else Modifier.pointerInput(Unit) {
                            fun tap(p: Offset) {
                                val word = if (blurred) null else layout?.let { wordAt(it, p, ranges) }
                                tapHandler?.invoke(word ?: SubtitleTap.Box)
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown().also { it.consume() }
                                // Lifted before the long press: a tap (Lifted's up is null when it moved away).
                                val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { Lifted(waitForUpOrCancellation()) }
                                val l = layout
                                when {
                                    lifted != null -> lifted.up?.let { it.consume(); tap(it.position) }
                                    !selectable || l == null -> waitForUpOrCancellation()?.let { it.consume(); tap(it.position) }
                                    else -> {
                                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        val first = charAt(l, down.position)
                                        selecting = first to first
                                        while (true) {
                                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                            change.consume()
                                            if (!change.pressed) break
                                            selecting = first to charAt(l, change.position)
                                        }
                                        val picked = selecting?.let { (a, b) -> selectionOf(textNow, a, b) }?.let { textNow.substring(it).replace(FACE, "").trim() }
                                        selecting = null
                                        if (!picked.isNullOrEmpty()) selectHandler?.invoke(picked)
                                    }
                                }
                            }
                        })
                        .then(if (onHover == null) Modifier else Modifier.pointerInput(Unit) {
                            var last: SubtitleTap.Word? = null
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent()
                                    if (e.type != PointerEventType.Move && e.type != PointerEventType.Exit) continue
                                    val p = e.changes.first().position
                                    val word = if (e.type == PointerEventType.Exit || blurred) null else layout?.let { wordAt(it, p, ranges) }
                                    if (word == last) continue
                                    last = word
                                    val r = word?.let { w -> ranges.firstOrNull { it.second == w }?.first }
                                    hoverHandler?.invoke(word, coords?.let { c -> anchorOf(c, layout, r) })
                                }
                            }
                        }))
                if (bare) pickTag?.let { PickTag(it.first, it.second, layout, range, Modifier.align(Alignment.TopStart)) }
                }
            }
            if (englishText.isNotEmpty()) {
                // Blurred the same way as the German above.
                val shadow = if (ctl.blurEnglish && !paused) shadowOnly(
                    AnnotatedString(englishText, listOf(AnnotatedString.Range(SpanStyle(Colors.dim), 0, englishText.length))),
                    with(density) { 20.dp.toPx() }) else null
                Box(Modifier.padding(top = if (germanText.isEmpty()) 0.dp else 8.dp), contentAlignment = Alignment.Center) {
                    if (shadow != null) repeat(3) { Text(shadow, style = englishStyle(size)) }
                    Text(shadow ?: AnnotatedString(englishText), style = englishStyle(size).copy(shadow = if (shadow == null) textShadow(style.shadow) else null), color = Colors.dim)
                }
            }
        }
    }

    // Where the selected word is on screen, for the meaning box.
    SideEffect { onAnchor(anchored(coords?.let { anchorOf(it, layout, range) })) }
}

/** The lines [Subtitles] shows: the German, the English, the line being said. */
private data class Shown(val german: List<Cue>, val english: List<Line>, val current: Cue?)

/** What the subtitles show now; null for nothing. */
private fun shown(ctl: SceneController, picker: WordPicker): Shown? = lines(ctl, picker) ?: SAMPLE.takeIf { ctl.settings.subtitleStyleOpen }

private val SAMPLE_CUE = Cue(0.0, 1.0, listOf(Segment(SAMPLE_JAPANESE, null)))
private val SAMPLE = Shown(listOf(SAMPLE_CUE), listOf(Line(0.0, 1.0, SAMPLE_ENGLISH)), SAMPLE_CUE)

private fun lines(ctl: SceneController, picker: WordPicker): Shown? {
    val picking = picker.isOpen
    if (!picking && !ctl.showTarget && !ctl.showEnglish) return null
    val scene = ctl.scene
    val current = if (picking) scene.cues.getOrNull(picker.line) else ctl.currentCue()
    val pos = ctl.position
    val paused = !ctl.playing || picking
    if (ctl.onlyPaused && !paused) return null
    val german: List<Cue> = when {
        picking -> scene.cues
        !ctl.showTarget -> emptyList()
        paused -> scene.cues
        current != null && pos <= current.end + 0.6 -> listOf(current)
        else -> emptyList()
    }
    val english = when {
        !ctl.showEnglish -> emptyList()
        paused -> scene.english
        else -> scene.english.filter { it.start - 0.1 <= pos && pos <= it.end + 0.6 }.takeLast(1)
    }
    return if (german.isEmpty() && english.isEmpty()) null else Shown(german, english, current)
}

/** The text with every span drawn as a blurred shadow of its colour and no letters. */
private fun shadowOnly(text: AnnotatedString, radius: Float): AnnotatedString = buildAnnotatedString {
    append(text.text)
    text.spanStyles.forEach { r ->
        val color = if (r.item.color.isSpecified) r.item.color else Colors.text
        addStyle(SpanStyle(color = Color.Transparent, shadow = Shadow(color, blurRadius = radius)), r.start, r.end)
    }
    // The faces' places (inline content), so their stand-in character isn't drawn.
    text.getStringAnnotations(0, text.length).forEach { addStringAnnotation(it.tag, it.item, it.start, it.end) }
}

/** A tap on the subtitles: on a word (line and segment of the scene), or anywhere else on the box. */
sealed interface SubtitleTap {
    data class Word(val line: Int, val seg: Int) : SubtitleTap
    data object Box : SubtitleTap
}

private class Lifted(val up: androidx.compose.ui.input.pointer.PointerInputChange?)

/** The character under [p] (a caret offset is between characters; past a line's end: its last character). */
private fun charAt(l: TextLayoutResult, p: Offset): Int {
    val o = l.getOffsetForPosition(p)
    val last = l.layoutInput.text.length - 1
    return if (o <= last && l.getBoundingBox(o).contains(p)) o else (o - 1).coerceAtLeast(0)
}

/** The characters from [a] to [b] of the subtitles' [text], kept to [a]'s line (one cue a selection). */
private fun selectionOf(text: String, a: Int, b: Int): IntRange? {
    if (a !in text.indices || text[a] == '\n') return null
    val start = text.lastIndexOf('\n', a) + 1
    val end = text.indexOf('\n', a).let { if (it < 0) text.length else it } - 1
    return minOf(a, b.coerceIn(start, end))..maxOf(a, b.coerceIn(start, end))
}

/** The word under [p] (local to the text), only when the finger is really on it, not just nearest to it. */
private fun wordAt(l: TextLayoutResult, p: Offset, ranges: List<Pair<IntRange, SubtitleTap.Word>>): SubtitleTap.Word? {
    val slop = 6f // px around a word that still counts as on it
    return ranges.firstOrNull { (r, _) ->
        r.any { i -> l.getBoundingBox(i).inflate(slop).contains(p) }
    }?.second
}

/** The screen rectangle of characters [range] of the laid-out text, or null. */
private fun anchorOf(c: LayoutCoordinates, l: TextLayoutResult?, range: IntRange?): Rect? {
    if (range == null || l == null || !c.isAttached || range.last >= l.layoutInput.text.length) return null
    val first = l.getBoundingBox(range.first)
    val box = Rect(first.left, first.top, l.getBoundingBox(range.last).right, first.bottom)
    return Rect(c.localToRoot(Offset(box.left, box.top)), box.size)
}

/** The character a face stands for in the subtitles' text. */
private const val FACE = "�"

private fun colored(cue: Cue, words: Map<String, Word>, dim: Boolean, selected: Int = -1, faces: Set<String> = emptySet(), plain: Boolean = false, bare: Boolean = false,
                    plainColor: Color = Colors.text): AnnotatedString =
    buildAnnotatedString {
        val base = if (dim) Colors.dim else plainColor
        cue.segments.forEachIndexed { i, seg ->
            if (seg.word in faces) appendInlineContent(seg.word!!, FACE)
            val shown = wordColor(if (plain) "k" else seg.word?.let { words[it]?.shownFor(seg.text) ?: "u" }, base)
            val color = if (dim && shown != base) shown.copy(alpha = 0.7f) else shown
            val style = if (i != selected) SpanStyle(color = color)
                else if (bare) SpanStyle(color = BARE_PICKED_TEXT, background = Color.White) else pickedStyle(color)
            withStyle(style) { append(seg.text) }
        }
    }

private val PHRASES = androidx.compose.ui.text.style.LineBreak(androidx.compose.ui.text.style.LineBreak.Strategy.Balanced,
    androidx.compose.ui.text.style.LineBreak.Strictness.Strict, androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase)
