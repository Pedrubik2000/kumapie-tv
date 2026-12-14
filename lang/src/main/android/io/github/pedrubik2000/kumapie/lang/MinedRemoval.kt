package io.github.pedrubik2000.kumapie.lang

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val seen = java.util.WeakHashMap<KnownWords, HashMap<String, Pair<Int, Long?>>>()

fun KnownWords.minedNote(key: String): Long? {
    val version = cardIndex.version
    val mine = synchronized(seen) { seen.getOrPut(this) { HashMap() } }
    synchronized(mine) { mine[key]?.takeIf { it.first == version }?.let { return it.second } }
    val note = ankiApp()?.let { pkg -> cardIndex.cards(key).firstOrNull()?.noteId?.takeIf { Cards.get(context).madeHere(pkg, it) } }
    synchronized(mine) { mine[key] = version to note }
    return note
}

suspend fun KnownWords.removeMined(note: Long): Boolean = withContext(Dispatchers.IO) {
    val pkg = ankiApp() ?: return@withContext false
    Cards.get(context).removeMined(pkg, note).also { if (it) reloadCards() }
}
