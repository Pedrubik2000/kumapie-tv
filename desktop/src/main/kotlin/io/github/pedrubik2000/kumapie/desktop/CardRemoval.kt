package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kumahub.srs.CardDelete
import org.json.JSONArray
import org.json.JSONObject

internal object CardRemoval {
    const val MARK = "kumapie::pc"
    const val UNDO_MS = 5_000L

    var changed by mutableIntStateOf(0)
        private set
    var minedAt by mutableLongStateOf(0L)
        private set
    @Volatile var removed: Set<String> = emptySet()
        private set
    @Volatile private var last: Long? = null

    fun mined(id: Long, now: Long = System.currentTimeMillis()) { last = id; minedAt = now }

    fun canUndo(now: Long = System.currentTimeMillis()) = last != null && now - minedAt <= UNDO_MS

    fun undo(now: Long = System.currentTimeMillis()): Boolean {
        val id = last?.takeIf { canUndo(now) } ?: return false
        last = null
        return removeNotes(listOf(id))
    }

    fun done(words: Collection<String>) {
        removed = words.toSet()
        changed++
        dueNow = runCatching { Store.own.due().size }.getOrDefault(dueNow)
    }

    fun deleteCard(id: Long): Boolean = synchronized(Store.srs.mineLock) { CardDelete.delete(Store.srs, id) }?.also { done(listOf(it.word)) } != null

    fun removeNotes(ids: List<Long>): Boolean = ids.isNotEmpty() && if (CardsTo.anki) ankiNotes(ids) else ids.map { note ->
        Store.srs.cards(listOf(note)).firstOrNull()?.let { deleteCard(it.id) } == true
    }.all { it }

    private fun ankiNotes(ids: List<Long>): Boolean {
        val info = KnownSources.call("notesInfo", JSONObject().put("notes", JSONArray(ids))) as JSONArray
        val ours = (0 until info.length()).map(info::getJSONObject).filter { n -> n.optJSONArray("tags")?.let { t -> (0 until t.length()).any { t.getString(it) == MARK } } == true }
        if (ours.size != ids.size) return false
        KnownSources.call("deleteNotes", JSONObject().put("notes", JSONArray(ours.map { it.getLong("noteId") })))
        done(ours.map { it.getJSONObject("fields").getJSONObject("Word").getString("value") })
        return true
    }
}
