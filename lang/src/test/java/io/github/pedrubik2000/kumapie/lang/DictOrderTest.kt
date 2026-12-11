package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class DictOrderTest {
    private fun d(t: String, on: Boolean = true, lang: String = "ja") = YomitanDictionaries.Dict("f$t", t, lang, "", 1, 0, 0, 0, on)
    private fun titles(l: List<YomitanDictionaries.Dict>) = l.map { it.title + if (it.enabled) "" else "-" }

    @Test fun theOrderAndSwitchesTravel() {
        val tablet = listOf(d("JMdict"), d("Shinmeikai"), d("JPDB"))
        val pc = listOf(d("JPDB"), d("JMdict", on = false), d("Shinmeikai"))
        assertEquals(listOf("JMdict", "Shinmeikai", "JPDB"), titles(DictOrder.apply(pc, DictOrder.of(tablet))))
        assertEquals(listOf("JPDB", "JMdict-", "Shinmeikai"), titles(DictOrder.apply(tablet, DictOrder.of(pc))))
    }

    @Test fun aDictionaryOnlyHereKeepsItsPlace() {
        val tablet = listOf(d("JMdict"), d("Shinmeikai"), d("JPDB"))
        val pc = listOf(d("JMdict"))
        assertEquals(listOf("JMdict", "Shinmeikai", "JPDB"), titles(DictOrder.apply(tablet, DictOrder.of(pc))))
        val other = listOf(d("JPDB"), d("Daijirin"), d("JMdict"))
        assertEquals(listOf("JMdict", "Daijirin", "JPDB"), titles(DictOrder.apply(other, DictOrder.of(tablet))))
    }

    @Test fun seriesCharactersAndBadInputStayPut() {
        val list = listOf(d("JMdict"), d(SeriesCharacterIds.TITLE + " 1"), d("JPDB"))
        assertEquals(list, DictOrder.apply(list, "not json"))
        assertEquals(listOf("JPDB", SeriesCharacterIds.TITLE + " 1", "JMdict"),
            titles(DictOrder.apply(list, """[{"t":"JPDB","l":"ja","on":true},{"t":"JMdict","l":"ja","on":true}]""")))
    }
}
