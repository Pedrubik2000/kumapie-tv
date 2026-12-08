package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

val STATUS_STEPS = listOf("PLANNING", "CURRENT", "COMPLETED", "PAUSED", "DROPPED")

fun statusSteps(status: String?): List<String> =
    if (status == "REPEATING") STATUS_STEPS.map { if (it == "CURRENT") "REPEATING" else it } else STATUS_STEPS

internal class TitleEdits(onStatus: (String) -> Unit, onScore: (Double) -> Unit) {
    val status = Stepper(STATUS_STEPS, null, onStatus)
    val score = Stepper(listOf(0.0), 0.0, onScore)
    var scoreOn by mutableStateOf(false)
        private set

    fun rebase(data: CardData, format: String?) {
        status.rebase(data.status, statusSteps(data.status))
        scoreOn = format != null
        if (format != null) scoreSteps(format).let { score.rebase(scoreStart(it, data.score), it) }
    }

    fun commit() {
        status.commit()
        score.commit()
    }
}
