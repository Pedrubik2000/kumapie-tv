package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.BestForYou
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr

enum class DiscoverMode {
    PICK, DUEL, BROWSE;

    fun label(): String = when (this) {
        PICK -> tr("Pick for me")
        DUEL -> tr("This or that")
        BROWSE -> tr("Browse")
    }
}

const val NEXT_PICKS = 4
const val DUEL_SIZE = 8

class Picks(val current: Mine?, val next: List<Mine>)

fun pickFrom(field: List<Mine>, chosen: Int?): Picks {
    val current = field.firstOrNull { it.anilistId == chosen } ?: field.firstOrNull()
    return Picks(current, field.filter { it !== current }.take(NEXT_PICKS))
}

fun bestItems(all: List<Mine>): List<BestForYou.Item> =
    all.map { BestForYou.Item(it.anilistId, true, it.status, it.score, "", it.average.takeIf { a -> a > 0 }, it.genres) }

fun planningOrder(all: List<Mine>): List<Mine> {
    val byId = all.associateBy { it.anilistId }
    return BestForYou.planning(bestItems(all)).mapNotNull { byId[it] }
}

class Ranked(val list: List<Mine>, val items: List<BestForYou.Item>)

const val UNDO_MS = 6_000L

class Undo(val skip: Boolean, val id: Int, val until: Long)

@Stable
class PickState(private val store: PickStore, val clock: () -> Long = System::currentTimeMillis) {
    var hidden by mutableStateOf(store.hidden())
    var chosen by mutableStateOf<Int?>(null)
    var ready by mutableStateOf(false)
    var duel: Knockout? = null
    var undo by mutableStateOf<Undo?>(null)

    fun notForMe(id: Int, name: String) {
        store.notForMe(id, name)
        hidden = store.hidden()
        chosen = null
        duel = null
        undo = Undo(false, id, clock() + UNDO_MS)
    }

    fun skip(id: Int) {
        store.skip(id)
        hidden = store.hidden()
        chosen = null
        duel = null
        undo = Undo(true, id, clock() + UNDO_MS)
    }

    fun modeChanged(from: DiscoverMode, to: DiscoverMode) {
        if (from != to) undo = null
    }

    var toHome = false

    fun neverList(): List<Pair<Int, String>> = store.neverList()

    fun unhide(id: Int) {
        store.undoNotForMe(id)
        hidden = store.hidden()
    }

    fun liveUndo(): Undo? = undo?.takeIf { clock() < it.until }

    fun undoLast(): Boolean {
        val u = undo ?: return false
        if (u.skip) store.undoSkip(u.id) else store.undoNotForMe(u.id)
        hidden = store.hidden()
        chosen = u.id
        duel = null
        undo = null
        return true
    }

}
