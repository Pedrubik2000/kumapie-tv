package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.i18n.tr

object Onboarding {
    const val DONE = "onb_done"
    const val COPIED = "onb_copied"
    const val HUB = "onb_hub"

    const val SYNC = "sync"
    const val WATCHING = "watching"
    const val LOOKUP = "lookup"
    const val REVIEW = "review"
    const val SHOWS = "shows"
    const val SOURCES = "sources"
    const val DEVICE = "device"
    val STEPS = listOf(SYNC, WATCHING, LOOKUP, REVIEW, SHOWS, SOURCES, DEVICE)
    val FORCED = setOf(LOOKUP, SHOWS, SOURCES)

    private val PARTS = mapOf(
        "sync" to listOf(SYNC), "colouring" to listOf(WATCHING, REVIEW), "anilist" to listOf(SHOWS),
        "keys" to listOf(SOURCES), "languages" to listOf(DEVICE),
    )

    fun stepsOf(parts: Collection<String>): Set<String> = parts.flatMap { PARTS[it] ?: listOfNotNull(it.takeIf(STEPS::contains)) }.toSet()

    enum class State { DONE, COPIED, NEEDED, OPTIONAL }

    data class Item(val step: String, val label: String, val state: State, val sub: String)

    private fun applies(step: String, learningJa: Boolean) = learningJa || (step != WATCHING && step != REVIEW)

    fun next(done: Set<String>, learningJa: Boolean): String? = STEPS.firstOrNull { it !in done && applies(it, learningJa) }

    fun counted(learningJa: Boolean): List<String> = STEPS.filter { applies(it, learningJa) }

    fun list(done: Set<String>, copied: Set<String>, learningJa: Boolean, detail: Map<String, String> = emptyMap(), current: String? = null, hub: String = ""): List<Item> =
        STEPS.filter { applies(it, learningJa) }.map { s ->
            val state = when {
                s in done -> State.DONE
                s in copied -> State.COPIED
                s in FORCED -> State.NEEDED
                else -> State.OPTIONAL
            }
            val sub = if (s == current && s in detail) detail.getValue(s) else when (state) {
                State.COPIED -> detail[s] ?: if (hub.isEmpty()) tr("copied") else tr("copied from %s", hub)
                State.DONE -> detail[s] ?: tr("Done")
                State.OPTIONAL -> tr("Optional")
                State.NEEDED -> tr("Needed")
            }
            Item(s, label(s), state, sub)
        }

    fun label(step: String) = when (step) {
        SYNC -> tr("Sync")
        WATCHING -> tr("Watching")
        LOOKUP -> tr("Looking up words")
        REVIEW -> tr("Review")
        SHOWS -> tr("Shows")
        SOURCES -> tr("Video sources")
        else -> tr("On this device")
    }

    fun done(prefs: SharedPreferences): Set<String> = prefs.getStringSet(DONE, emptySet()).orEmpty().map { if (it == "main") SYNC else it }.toSet()
    fun copied(prefs: SharedPreferences): Set<String> = prefs.getStringSet(COPIED, emptySet()).orEmpty()

    fun markDone(prefs: SharedPreferences, step: String) =
        prefs.edit().putStringSet(DONE, done(prefs) + step).apply()

    fun markCopied(prefs: SharedPreferences, steps: Collection<String>) =
        prefs.edit().putStringSet(COPIED, copied(prefs) + steps).apply()

    fun startFresh(prefs: SharedPreferences) =
        prefs.edit().putStringSet(DONE, done(prefs) + SYNC).remove(COPIED).apply()

    fun reset(prefs: SharedPreferences) = prefs.edit().remove(DONE).remove(COPIED).apply()
}
