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
import io.github.pedrubik2000.kumapie.player.cuesNow
import io.github.pedrubik2000.kumapie.player.englishNow
import io.github.pedrubik2000.kumapie.player.WordPicker

private val SIZES = listOf(34, 31, 28, 25, 22, 20, 18)

@Composable
fun Subtitles(ctl: SceneController, picker: WordPicker, onAnchor: (Rect?) -> Unit, onTap: ((SubtitleTap) -> Unit)? = null,
              aboveBox: Boolean = false,
              onBoxTop: (Float) -> Unit = {},
              onHover: ((SubtitleTap.Word?, ((Int, Int) -> Rect?)?) -> Unit)? = null,
              onSelect: ((String) -> Unit)? = null,
              bottomGap: androidx.compose.ui.unit.Dp = 40.dp,
              bare: Boolean = false,
              endShare: Float = 0f,
              lift: androidx.compose.ui.unit.Dp = 0.dp,
              marks: Map<String, Boolean> = emptyMap()) {
    val lines by remember(ctl, picker) { derivedStateOf { shown(ctl, picker) } }
    val shown = lines
    if (shown == null) {
        SideEffect { onAnchor(null) }
        return
    }
    val (target, english, current) = shown
    val picking = picker.isOpen
    val scene = ctl.scene
    val paused = !ctl.playing || picking
    val style = ctl.settings.subtitleStyle

    var selectedRange: IntRange? = null
    val wordRanges = mutableListOf<Pair<IntRange, SubtitleTap.Word>>()
    var pickTag: Pair<String, Color>? = null
    var selecting by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val faces = ctl.episode.portraits
    val targetText = buildAnnotatedString {
        target.forEachIndexed { i, cue ->
            if (i > 0) append('\n')
            val lineIndex = scene.cues.indexOf(cue)
            val selectedSeg = if (picking && lineIndex == picker.line && picker.seg < cue.segments.size) picker.seg else -1
            val start = length
            var at = start
            cue.segments.forEachIndexed { s, seg ->
                if (seg.word in faces) at++
                if (seg.word != null && lineIndex >= 0) wordRanges += (at until at + seg.text.length) to SubtitleTap.Word(lineIndex, s)
                at += seg.text.length
            }
            append(colored(cue, ctl.words, dim = picking && cue != current, selected = selectedSeg, faces = faces.keys, plain = ctl.plainWords, bare = bare, plainColor = plainColor(style.color)))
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
    val englishText = english.joinToString("\n") { it.text }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val range by rememberUpdatedState(selectedRange)
    val ranges by rememberUpdatedState(wordRanges.toList())
    val tapHandler by rememberUpdatedState(onTap)
    val hoverHandler by rememberUpdatedState(onHover)
    val selectHandler by rememberUpdatedState(onSelect)
    val textNow by rememberUpdatedState(targetText.text)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val selectable by rememberUpdatedState(onSelect != null && paused && !picking)
    var boxTop by remember { mutableStateOf<Float?>(null) }
    fun anchored(r: Rect?): Rect? = if (aboveBox && r != null) boxTop?.let { Rect(r.left, it, r.right, it) } ?: r else r
    val blurred by rememberUpdatedState(ctl.blurTarget && !paused)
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
        val share = if (picking) (if (bare) 0.45f else 0.55f) else if (paused) 2f / 3f else 1f / 3f
        val budget = minOf(maxHeight * share - bottomGap, maxHeight * 0.9f - bottom) - padV * 2
        val (textWidth, budgetPx) = with(density) { (boxWidth - padH * 2).roundToPx() to budget.toPx() }
        val fontName = ctl.settings.japaneseFont
        val jaFont = remember(ctl.lang, fontName) {
            if (ctl.lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) JapaneseFonts.family(fontName) else null
        }
        val jaLocale = if (ctl.lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) JapaneseFonts.LOCALE else null
        fun targetStyle(size: Int) = TextStyle(fontSize = size.sp, lineHeight = (size * 1.22f * SubtitleStyle.SPACING[style.spacing]).sp, textAlign = TextAlign.Center,
            fontFamily = jaFont, localeList = jaLocale, fontWeight = if (style.boldOn(bare)) FontWeight.Bold else null, lineBreak = PHRASES)
        fun englishStyle(size: Int) = TextStyle(fontSize = (size * style.english / 100f).sp,
            lineHeight = (size * style.english / 100f * 1.22f * SubtitleStyle.SPACING[style.spacing]).sp, textAlign = TextAlign.Center)
        val scaled = SIZES.map { (it * style.size / 100f).roundToInt() }
        val sizes = scaled + SIZES.filter { it < scaled.last() }
        val size = sizes.firstOrNull { s ->
            val limits = Constraints(maxWidth = textWidth)
            val g = if (targetText.isEmpty()) 0 else measurer.measure(targetText, targetStyle(s), constraints = limits).size.height
            val e = if (englishText.isEmpty()) 0 else measurer.measure(englishText, englishStyle(s), constraints = limits).size.height
            g + e + with(density) { 8.dp.toPx() } <= budgetPx
        } ?: SIZES.last()
        val strokePx = with(density) { style.borderDp(bare).dp.toPx() }
        if (bare) BottomShade()
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom).widthIn(max = boxWidth)
                .onGloballyPositioned { boxTop = it.boundsInRoot().top.also(onBoxTop) }
                .then(styleBox(style.boxIndex(bare)))
                .then(if (onTap == null) Modifier else Modifier.pointerInput(Unit) {
                    detectTapGestures { tapHandler?.invoke(SubtitleTap.Box) }
                })
                .padding(horizontal = padH, vertical = padV),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (targetText.isNotEmpty()) {
                val shadow = if (blurred) shadowOnly(targetText, with(density) { 20.dp.toPx() }) else null
                Box(contentAlignment = Alignment.Center) {
                if (shadow != null) repeat(3) { Text(shadow, style = targetStyle(size), inlineContent = faceContent) }
                if (strokePx > 0f && shadow == null) Text(bareOutline(targetText), color = Color.Black, inlineContent = faceContent, modifier = Modifier.clearAndSetSemantics { },
                    style = targetStyle(size).copy(drawStyle = Stroke(strokePx, join = StrokeJoin.Round)))
                Text(shadow ?: targetText,
                    style = targetStyle(size).copy(shadow = if (shadow == null) textShadow(style.shadow) else null), color = plainColor(style.color),
                    onTextLayout = { layout = it }, inlineContent = faceContent,
                    modifier = Modifier
                        .wordMarks({ layout }, { ranges }, scene, marks)
                        .onGloballyPositioned { coords = it; onAnchor(anchored(anchorOf(it, layout, range))) }
                        .then(if (onTap == null) Modifier else Modifier.pointerInput(Unit) {
                            fun tap(p: Offset) {
                                val word = if (blurred) null else layout?.let { l -> wordAt(l, p, ranges)?.let { w -> (ranges.first { it.second == w.copy(char = 0) }.first.first + w.char).let { i -> w.copy(onScreen = onScreen(coords, l, i..i)) } } }
                                tapHandler?.invoke(word ?: SubtitleTap.Box)
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown().also { it.consume() }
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
                                    val start = word?.let { w -> ranges.firstOrNull { it.second == w.copy(char = 0) }?.first?.first }
                                    hoverHandler?.invoke(word, start?.let { s -> { from: Int, len: Int ->
                                        layout?.let { l -> coords?.let { c -> anchorOf(c, l, spanOf(l.layoutInput.text.text, s + from, len)) } } } })
                                }
                            }
                        }))
                if (bare) pickTag?.let { PickTag(it.first, it.second, layout, range, Modifier.align(Alignment.TopStart)) }
                }
            }
            if (englishText.isNotEmpty()) {
                val shadow = if (ctl.blurEnglish && !paused) shadowOnly(
                    AnnotatedString(englishText, listOf(AnnotatedString.Range(SpanStyle(Colors.dim), 0, englishText.length))),
                    with(density) { 20.dp.toPx() }) else null
                Box(Modifier.padding(top = if (targetText.isEmpty()) 0.dp else 8.dp), contentAlignment = Alignment.Center) {
                    if (shadow != null) repeat(3) { Text(shadow, style = englishStyle(size)) }
                    Text(shadow ?: AnnotatedString(englishText), style = englishStyle(size).copy(shadow = if (shadow == null) textShadow(style.shadow) else null), color = Colors.dim)
                }
            }
        }
    }

    SideEffect { onAnchor(anchored(coords?.let { anchorOf(it, layout, range) })) }
}

private data class Shown(val target: List<Cue>, val english: List<Line>, val current: Cue?)

private fun shown(ctl: SceneController, picker: WordPicker): Shown? = lines(ctl, picker) ?: SAMPLE.takeIf { ctl.settings.subtitleStyleOpen }

private val SAMPLE_CUE = Cue(0.0, 1.0, listOf(Segment(SAMPLE_JAPANESE, null)))
private val SAMPLE = Shown(listOf(SAMPLE_CUE), listOf(Line(0.0, 1.0, SAMPLE_ENGLISH)), SAMPLE_CUE)

private fun lines(ctl: SceneController, picker: WordPicker): Shown? {
    val picking = picker.isOpen
    if (!picking && !ctl.showTarget && !ctl.showEnglish) return null
    val scene = ctl.scene
    val current = if (picking) scene.cues.getOrNull(picker.line) else ctl.currentCue()
    if (ctl.onlyPaused && ctl.playing && !picking) return null
    val target: List<Cue> = when {
        picking -> scene.cues
        !ctl.showTarget -> emptyList()
        else -> ctl.cuesNow().filter { c -> c.segments.any { it.text.isNotBlank() } }
    }
    val english = when {
        !ctl.showEnglish -> emptyList()
        picking -> scene.english
        else -> ctl.englishNow().filter { it.text.isNotBlank() }
    }
    return if (target.isEmpty() && english.isEmpty()) null else Shown(target, english, current)
}

private fun shadowOnly(text: AnnotatedString, radius: Float): AnnotatedString = buildAnnotatedString {
    append(text.text)
    text.spanStyles.forEach { r ->
        val color = if (r.item.color.isSpecified) r.item.color else Colors.text
        addStyle(SpanStyle(color = Color.Transparent, shadow = Shadow(color, blurRadius = radius)), r.start, r.end)
    }
    text.getStringAnnotations(0, text.length).forEach { addStringAnnotation(it.tag, it.item, it.start, it.end) }
}

sealed interface SubtitleTap {
    data class Word(val line: Int, val seg: Int, val onScreen: Rect? = null, val char: Int = 0) : SubtitleTap
    data object Box : SubtitleTap
}

private class Lifted(val up: androidx.compose.ui.input.pointer.PointerInputChange?)

private fun charAt(l: TextLayoutResult, p: Offset): Int {
    val o = l.getOffsetForPosition(p)
    val last = l.layoutInput.text.length - 1
    return if (o <= last && l.getBoundingBox(o).contains(p)) o else (o - 1).coerceAtLeast(0)
}

private fun selectionOf(text: String, a: Int, b: Int): IntRange? {
    if (a !in text.indices || text[a] == '\n') return null
    val start = text.lastIndexOf('\n', a) + 1
    val end = text.indexOf('\n', a).let { if (it < 0) text.length else it } - 1
    return minOf(a, b.coerceIn(start, end))..maxOf(a, b.coerceIn(start, end))
}

private fun wordAt(l: TextLayoutResult, p: Offset, ranges: List<Pair<IntRange, SubtitleTap.Word>>): SubtitleTap.Word? {
    val (r, w) = ranges.firstOrNull { (r, _) -> r.any { i -> l.getBoundingBox(i).inflate(6f).contains(p) } } ?: return null
    val i = r.firstOrNull { l.getBoundingBox(it).contains(p) } ?: r.minBy { (l.getBoundingBox(it).center - p).getDistanceSquared() }
    return w.copy(char = i - r.first)
}

private fun spanOf(text: String, start: Int, len: Int): IntRange? {
    var end = start
    var n = 0
    while (end < text.length && n < len && text[end] != '\n') { if (text[end] != FACE[0]) n++; end++ }
    return if (end > start) start until end else null
}

private fun onScreen(c: LayoutCoordinates?, l: TextLayoutResult, r: IntRange): Rect? {
    if (c == null || !c.isAttached) return null
    val first = l.getBoundingBox(r.first)
    val right = r.lastOrNull { l.getLineForOffset(it) == l.getLineForOffset(r.first) }?.let { l.getBoundingBox(it).right } ?: first.right
    return Rect(c.localToScreen(Offset(first.left, first.top)), c.localToScreen(Offset(right, first.bottom)))
}

private fun anchorOf(c: LayoutCoordinates, l: TextLayoutResult?, range: IntRange?): Rect? {
    if (range == null || l == null || !c.isAttached || range.last >= l.layoutInput.text.length) return null
    val first = l.getBoundingBox(range.first)
    val last = range.lastOrNull { l.getLineForOffset(it) == l.getLineForOffset(range.first) } ?: range.first
    val box = Rect(first.left, first.top, l.getBoundingBox(last).right, first.bottom)
    return Rect(c.localToRoot(Offset(box.left, box.top)), box.size)
}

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
