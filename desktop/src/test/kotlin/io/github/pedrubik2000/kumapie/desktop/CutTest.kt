package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertTrue

class CutTest {
    @Test
    fun opusCutIsOggOpus() {
        val clip = System.getenv("KUMAPIE_TEST_CLIP")?.takeIf { java.io.File(it).isFile } ?: return
        val f = checkNotNull(PcCut.line(clip, 0, 3000, opus = true))
        val head = f.readBytes().take(64).toByteArray().toString(Charsets.ISO_8859_1)
        f.delete()
        assertTrue(head.startsWith("OggS") && "OpusHead" in head, head)
    }
}
