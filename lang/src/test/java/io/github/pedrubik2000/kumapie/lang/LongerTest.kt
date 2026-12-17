package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class LongerTest {
    private fun term(e: String, r: String) = YomitanDictionaries.Term(e, r, listOf(YomitanDictionaries.Glossary("JMdict", listOf("x"), "", raw = "[\"x\"]")), emptyList(), emptyList())

    @Test fun onlyMatchesLongerThanThePickedPieceLongestFirst() {
        val scanned = listOf("書き込む" to term("書き込む", "かきこむ"), "書き" to term("書き", "かき"), "書く" to term("書く", "かく"),
            "書き込み" to term("書き込み", "かきこみ"), "書きこ" to term("書く", "かく"))
        val got = longerThan(scanned, "書き", "書く")
        assertEquals(listOf("書き込む", "書き込み"), got.map { it.expression })
    }
}
