package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.lang.ImportedSources
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class KnownWordFileTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun readsJitenAndPlainText() {
        val lines = sequenceOf("\uFEFFword,reading,rank", "\"本\",ほん,2", "本", " 犬 ", "猫\t3", "# notes", "")
        assertEquals(setOf("本", "犬", "猫"), parseKnownWords(lines))
    }

    @Test fun replacementKeepsOtherSources() {
        val dir = folder.root
        val sources = ImportedSources(dir, File(dir, "imported.txt"))
        sources.write(ImportedSources.JITEN, setOf("本"))
        val file = File(dir, "imported/file.txt")
        replaceKnownFile(file, setOf("犬"))
        replaceKnownFile(file, setOf("猫"))
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { replaceKnownFile(file, emptySet()) }
        assertEquals(setOf("本", "猫"), ImportedSources.union(sources.read()))
        file.delete()
        assertEquals(setOf("本"), ImportedSources.union(sources.read()))
    }
}
