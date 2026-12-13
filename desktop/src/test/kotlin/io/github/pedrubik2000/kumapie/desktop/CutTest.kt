package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertTrue

class CutTest {
    @Test
    fun opusCutIsOggOpus() {
        val clip = System.getenv("KUMAPIE_TEST_CLIP")?.takeIf { java.io.File(it).isFile } ?: return
        for (at in listOf(0L, 99_000L, 1_300_000L)) {
            val f = checkNotNull(PcCut.line(clip, at, at + 2500, opus = true)) { "no audio cut at $at ms" }
            val head = f.readBytes().take(64).toByteArray().toString(Charsets.ISO_8859_1)
            val size = f.length()
            f.delete()
            assertTrue(head.startsWith("OggS") && "OpusHead" in head, head)
            assertTrue(size < 100_000, "a 2.5 s cut at $at ms is $size bytes")
        }
    }
}
