package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kumahub.srs.CardDelete
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

internal object CardRemoval {
    const val MARK = "kumapie::pc"
    const val UNDO_MS = 5_000L

    var changed by mutableIntStateOf(0)
        private set
    var minedAt by mutableLongStateOf(0L)
        private set
    private val gone = ConcurrentHashMap.newKeySet<String>()
    private val prior = ConcurrentHashMap<String, String>()
    private val last = AtomicReference<Long?>(null)

    fun mined(id: Long, now: Long = System.currentTimeMillis()) { last.set(id); minedAt = now }

    fun clear() { last.set(null) }

    fun before(forms: Collection<String>, card: String?) { forms.forEach { prior[it] = card.orEmpty() } }

    fun priorCard(forms: Collection<String>): String = forms.mapNotNull { prior.remove(it) }.firstOrNull { it.isNotEmpty() } ?: "u"

    fun take(): Set<String> = gone.toSet().also { gone.removeAll(it) }

    fun canUndo(now: Long = System.currentTimeMillis()) = last.get() != null && now - minedAt <= UNDO_MS

    fun undo(now: Long = System.currentTimeMillis()): Boolean {
        if (!canUndo(now)) return false
        val id = last.getAndSet(null) ?: return false
        return removeNotes(listOf(id))
    }

    @Synchronized fun done(words: Collection<String>) {
        gone.addAll(words)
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
        val words = ours.mapNotNull { it.optJSONObject("fields")?.optJSONObject("Word")?.optString("value")?.ifEmpty { null } }
        KnownSources.call("deleteNotes", JSONObject().put("notes", JSONArray(ours.map { it.getLong("noteId") })))
        done(words)
        return true
    }
}
