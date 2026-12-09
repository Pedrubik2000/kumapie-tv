package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.Dict
import org.junit.Assert.assertEquals
import org.junit.Test

class DictListTest {
    private fun dict(folder: String, title: String = folder.substringAfterLast('/'), on: Boolean = true) = Dict(folder, title, "ja", "1", 1, 0, 0, 0, on)

    @Test fun reimportingATitleHachidoriAlsoHasLeavesOneEntryWhereTheFirstWas() {
        val list = listOf(dict("A"), dict(".hdw-generation-2/JMdict", on = false), dict("B"), dict("JMdict"))
        val (next, gone) = withImported(list, dict("JMdict"), null)
        assertEquals(listOf("A", "JMdict", "B"), next.map { it.folder })
        assertEquals(false, next[1].enabled)
        assertEquals(setOf(".hdw-generation-2/JMdict", "JMdict"), gone.map { it.folder }.toSet())
    }

    @Test fun aNewTitleGoesLastAndReplacingKeepsItsPlace() {
        val list = listOf(dict("A"), dict("Old", title = "Older"), dict("B"))
        assertEquals(listOf("A", "Old", "B", "C"), withImported(list, dict("C"), null).first.map { it.folder })
        assertEquals(listOf("A", "New", "B"), withImported(list, dict("New", title = "Newer"), "Old").first.map { it.folder })
    }
}
