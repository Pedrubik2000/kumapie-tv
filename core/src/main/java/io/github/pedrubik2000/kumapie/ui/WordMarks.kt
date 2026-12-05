package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextLayoutResult
import io.github.pedrubik2000.kumapie.data.Scene

fun Modifier.wordMarks(layout: () -> TextLayoutResult?, ranges: () -> List<Pair<IntRange, SubtitleTap.Word>>, scene: Scene, marks: Map<String, Boolean>): Modifier =
    if (marks.isEmpty()) this else drawBehind {
        val l = layout() ?: return@drawBehind
        for ((r, w) in ranges()) {
            val failed = scene.cues.getOrNull(w.line)?.segments?.getOrNull(w.seg)?.word?.let { marks[it] } ?: continue
            val a = l.getBoundingBox(r.first)
            drawLine(if (failed) Colors.unknown else Colors.text, Offset(a.left, a.bottom), Offset(l.getBoundingBox(r.last).right, a.bottom), 4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
        }
    }
