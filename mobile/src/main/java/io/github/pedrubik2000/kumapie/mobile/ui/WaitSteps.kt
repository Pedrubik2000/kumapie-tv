package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlin.math.exp

enum class WaitStep(val usualMs: Long, val label: () -> String) {
    SOURCES(4_000, { tr("Finding sources") }),
    READY(10_000, { tr("Getting the episode ready…").removeSuffix("…") }),
    OPEN(2_500, { tr("Opening the video…").removeSuffix("…") }),
    SUBS(3_000, { tr("Finding the Japanese subtitles…").removeSuffix("…") }),
    ALIGN(12_000, { tr("Aligning subtitles") }),
    WORDS(5_000, { tr("Colouring the words…").removeSuffix("…") }),
    CARDS(2_000, { tr("Loading your saved cards…").removeSuffix("…") }),
}

class WaitRow(val step: WaitStep, val label: String, val done: Boolean, val active: Boolean, val fill: Float, val real: Boolean, val leftMs: Long?)

class WaitClock(private val prefs: SharedPreferences, private val now: () -> Long) {
    private val opened = now()
    private val doneAt = HashMap<WaitStep, Long>()
    private val measured = HashSet<WaitStep>()

    fun usual(step: WaitStep): Long = prefs.getLong(KEY + step.name, step.usualMs)

    fun mark(done: Set<WaitStep>) {
        val t = now()
        for (step in WaitStep.entries) {
            if (step !in done || step in doneAt) continue
            val start = startOf(step)
            doneAt[step] = t
            if (start != null && step !in measured) {
                measured += step
                val took = t - start
                prefs.edit().putLong(KEY + step.name, (usual(step) * KEEP + took * (1 - KEEP)).toLong().coerceIn(MIN_MS, MAX_MS)).apply()
            }
        }
    }

    private fun startOf(step: WaitStep): Long? {
        val before = WaitStep.entries.takeWhile { it != step }
        if (before.any { it !in doneAt }) return null
        return before.maxOfOrNull { doneAt.getValue(it) }?.coerceAtLeast(opened) ?: opened
    }

    fun rows(done: Set<WaitStep>, real: Map<WaitStep, Float>, labels: Map<WaitStep, String>): List<WaitRow> {
        val t = now()
        val current = WaitStep.entries.firstOrNull { it !in done }
        return WaitStep.entries.map { step ->
            val label = labels[step] ?: step.label()
            if (step in done) return@map WaitRow(step, label, true, false, 1f, false, null)
            val pct = real[step]
            val active = step == current || pct != null
            if (!active) return@map WaitRow(step, label, false, false, 0f, false, null)
            if (pct != null) return@map WaitRow(step, label, false, true, pct, true, null)
            val since = t - (startOf(step) ?: t)
            val usual = usual(step)
            WaitRow(step, label, false, true, fill(since, usual), false, (usual - since).takeIf { it > 0 })
        }
    }

    companion object {
        private const val KEY = "wait_usual_ms_"
        private const val KEEP = 0.7
        private const val MIN_MS = 200L
        private const val MAX_MS = 120_000L
        private const val UP_TO = 0.9f
        private const val CREEP = 0.08f

        fun fill(since: Long, usual: Long): Float =
            if (since <= usual) UP_TO * since / usual
            else UP_TO + CREEP * (1 - exp(-(since - usual).toDouble() / usual)).toFloat()
    }
}
