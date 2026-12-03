package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Mine
import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesCharactersTest {
    private fun mine(id: Int, status: String) = Mine(id, "", "", "", "", "", "TV", null, status, 0, 0.0, 0, emptyList(), 0)
    private val titles = listOf(SeriesCharacters.title(1, "ベイビーステップ"), SeriesCharacters.title(2, "東のエデン"), SeriesCharacters.title(3, "x"))

    @Test fun completedAndDroppedGo() {
        val list = listOf(mine(1, "COMPLETED"), mine(2, "CURRENT"), mine(3, "DROPPED"))
        assertEquals(listOf(titles[0], titles[2]), SeriesCharacters.stale(titles, true, list))
    }

    @Test fun notOnTheListStays() = assertEquals(emptyList<String>(), SeriesCharacters.stale(titles, true, emptyList()))

    @Test fun switchOffRemovesAll() = assertEquals(titles, SeriesCharacters.stale(titles, false, emptyList()))

    @Test fun idFromTitle() {
        assertEquals(21709, SeriesCharacters.idOf(SeriesCharacters.title(21709, "ベイビー ステップ")))
        assertEquals(null, SeriesCharacters.idOf("Bee's Characters"))
    }
}
