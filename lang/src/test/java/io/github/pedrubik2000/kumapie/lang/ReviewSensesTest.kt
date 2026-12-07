package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewSensesTest {
    @Test fun sensesSplitLinesAndDropStyles() = assertEquals(listOf("1. palabras", "2. lenguaje & habla"),
        senses("""<div class="yomitan-glossary"><ol><li data-dictionary="d">1. palabras<br>2. lenguaje &amp; habla</li></ol></div><style>[data-dictionary="d"] { color: red }</style>"""))

    @Test fun listsRubyAndEntities() = assertEquals(listOf("名", "food", "漢字 → kanji", "two"),
        senses("""<span>名</span><ul><li>food</li></ul><div><ruby>漢字<rt class="gloss-sc-rt">かんじ</rt></ruby> &#X2192; kanji<br class="gloss-sc-br">two</div>"""))

    @Test fun emptyMeaningGivesNoSenses() = assertEquals(emptyList<String>(), senses(""))
}
