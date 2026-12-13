package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Mine
import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesCharactersTest {
    private fun mine(id: Int, status: String) = Mine(id, "", "", "", "", "", "TV", null, status, 0, 0.0, 0, emptyList(), 0)
    private val titles = listOf(SeriesCharacterIds.title(1, "ベイビーステップ"), SeriesCharacterIds.title(2, "東のエデン"), SeriesCharacterIds.title(3, "x"))

    @Test fun completedAndDroppedGo() {
        val list = listOf(mine(1, "COMPLETED"), mine(2, "CURRENT"), mine(3, "DROPPED"))
        assertEquals(listOf(titles[0], titles[2]), SeriesCharacterIds.stale(titles, true, list))
    }

    @Test fun notOnTheListStays() = assertEquals(emptyList<String>(), SeriesCharacterIds.stale(titles, true, emptyList()))

    @Test fun switchOffRemovesAll() = assertEquals(titles, SeriesCharacterIds.stale(titles, false, emptyList()))

    @Test fun portraitPathWithEscapedSlash() {
        val raw = """[{"type":"structured-content","content":[{"tag":"div","data":{"id":"portrait-container"},"content":{"tag":"img","path":"img\/c31667.jpg"}}]}]"""
        assertEquals("img/c31667.jpg", YomitanDictionaries.portraitPath(raw))
        assertEquals("img/c1.jpg", YomitanDictionaries.portraitPath(raw.replace("img\\/c31667", "img/c1")))
    }

    @Test fun idFromTitle() {
        assertEquals(21709, SeriesCharacterIds.idOf(SeriesCharacterIds.title(21709, "ベイビー ステップ")))
        assertEquals(null, SeriesCharacterIds.idOf("Bee's Characters"))
        assertEquals(null, SeriesCharacterIds.idOf("12345 Characters"))
        assertEquals(21709, SeriesCharacterIds.idOf("kumapie series characters · al:21709"))
        assertEquals("kumapie series characters · al-20946 Re Zero  a b", SeriesCharacterIds.title(20946, "Re:Zero? a\\b"))
        assertEquals(20946, SeriesCharacterIds.idOf(SeriesCharacterIds.title(20946, "Re:Zero")))
        assertEquals("kumapie series characters · al-7", SeriesCharacterIds.title(7, ""))
        assertEquals("kumapie series characters · al-7 Show", SeriesCharacterIds.title(7, "Show..."))
    }
}
