package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MoveWordsTest {
    @Test fun renamesOnlyTheMovedWordByPrefix() {
        val dir = Files.createTempDirectory("move").toFile()
        val s = Srs(JdbcSqlDb(File(dir, "ja.db")), "t")
        s.addCard("私[わたくし]", "私です。", "I", null, null, null, now = 1)
        s.addCard("猫[ねこ]", "猫です。", "cat", null, null, null, now = 2)
        s.moveWords()
        assertEquals(listOf("猫[ねこ]", "私[わたし]"), s.cards().map { it.word }.sorted())
    }
}
