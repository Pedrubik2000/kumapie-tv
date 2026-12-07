package io.github.pedrubik2000.kumapie

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ClassNameClashTest {
    private val root = File("..").canonicalFile
    private val annotation = """(?:@[\w.]+(?:\([^)]*\))?\s+)*"""
    private val declared = Regex("""^$annotation(?:(?:private|internal|public|data|enum|sealed|abstract|open|value|annotation|fun)\s+)*(?:class|object|interface)\s+([A-Z]\w*)""", RegexOption.MULTILINE)
    private val topLevel = Regex("""^(?:(?:private|internal|public|inline|suspend|tailrec|operator|const|lateinit|infix)\s+)*(?:fun|val|var)\s""", RegexOption.MULTILINE)

    private fun names(module: String): Map<String, String> = File(root, "$module/src/main").walk().filter { it.extension == "kt" }.flatMap { f ->
        val text = f.readText()
        val pkg = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1).orEmpty()
        val classes = declared.findAll(text).map { "$pkg.${it.groupValues[1]}" to "$module/${f.name}" }
        val facade = if (topLevel.containsMatchIn(text)) sequenceOf("$pkg.${f.nameWithoutExtension}Kt" to "$module/${f.name}") else emptySequence()
        classes + facade
    }.toMap()

    private fun clashes(first: String, second: String): List<String> {
        val theirs = names(second)
        return names(first).filterKeys { it in theirs }.map { (name, file) -> "$name: $file and ${theirs[name]}" }
    }

    @Test fun theSourcesAreFoundSoTheCheckIsNotVacuous() {
        assertTrue("app: ${names("app").size} names", names("app").size > 100)
        listOf("core", "lang", "mobile").forEach { assertTrue("$it: ${names(it).size} names", names(it).size > 50 || it == "lang") }
    }

    @Test fun anAnnotationBeforeClassOnTheSameLineStillCounts() {
        assertEquals("X", declared.find("@Stable internal class X(val a: Int)")?.groupValues?.get(1))
        assertEquals("Y", declared.find("@Suppress(\"a\") class Y")?.groupValues?.get(1))
    }

    @Test fun noClassOfTheTvAppSharesItsNameWithOneOfTheSharedModules() {
        assertEquals(emptyList<String>(), listOf("core", "lang").flatMap { clashes("app", it) })
    }

    @Test fun noClassOfThePhoneAppSharesItsNameWithOneOfTheSharedModules() {
        assertEquals(emptyList<String>(), listOf("core", "lang").flatMap { clashes("mobile", it) } + clashes("core", "lang"))
    }
}
