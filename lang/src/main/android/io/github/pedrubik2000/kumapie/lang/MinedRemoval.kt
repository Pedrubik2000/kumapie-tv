package io.github.pedrubik2000.kumapie.lang

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun KnownWords.minedNote(key: String): Long? {
    val pkg = ankiApp() ?: return null
    return cardIndex.cards(key).firstOrNull()?.noteId?.takeIf { Cards.get(context).madeHere(pkg, it) }
}

suspend fun KnownWords.removeMined(note: Long): Boolean = withContext(Dispatchers.IO) {
    val pkg = ankiApp() ?: return@withContext false
    Cards.get(context).removeMined(pkg, note).also { if (it) reloadCards() }
}
