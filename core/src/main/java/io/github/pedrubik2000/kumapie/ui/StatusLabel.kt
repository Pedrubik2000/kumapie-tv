package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.i18n.tr

fun statusLabel(status: String?, current: String = tr("Watching")): String = when (status) {
    "PLANNING" -> tr("Planning")
    "CURRENT" -> current
    "REPEATING" -> tr("Rewatching")
    "COMPLETED" -> tr("Completed")
    "PAUSED" -> tr("Paused")
    "DROPPED" -> tr("Dropped")
    else -> tr("Not on your list")
}
