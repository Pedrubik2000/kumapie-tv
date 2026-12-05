package io.github.pedrubik2000.kumapie.player

import io.github.pedrubik2000.kumapie.data.Scene

const val OPENING_BY = 480.0

fun songGap(scenes: List<Scene>, from: Double, to: Double, pos: Double) =
    from < OPENING_BY || scenes.none { it.spoken && it.start > pos } || scenes.any { it.song && it.start < to && it.end > from }
