package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.MkvIndex
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

class EmbeddedEnglishTest {
    private fun vint(n: Int): ByteArray = if (n < 127) byteArrayOf((0x80 or n).toByte()) else byteArrayOf((0x40 or (n shr 8)).toByte(), n.toByte())

    private fun el(id: Long, body: ByteArray): ByteArray {
        val idBytes = generateSequence(id) { it shr 8 }.takeWhile { it > 0 }.map { it.toByte() }.toList().reversed().toByteArray()
        return idBytes + vint(body.size) + body
    }

    private fun num(id: Long, v: Int) = el(id, byteArrayOf(v.toByte()))
    private fun n4(id: Long, v: Int) = el(id, byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte()))
    private fun txt(id: Long, s: String) = el(id, s.toByteArray())

    private fun track(n: Int, codec: String, name: String, lang: String? = "eng") = el(0xAE, num(0xD7, n) + num(0x83, 17) + txt(0x86, codec) + (lang?.let { txt(0x22B59C, it) } ?: ByteArray(0)) + txt(0x536E, name))

    private fun block(track: Int, rel: Int, duration: Int, text: String) =
        el(0xA0, el(0xA1, vint(track) + byteArrayOf((rel shr 8).toByte(), rel.toByte(), 0) + text.toByteArray()) + el(0x9B, byteArrayOf((duration shr 8).toByte(), duration.toByte())))

    private fun cluster(ms: Int, vararg blocks: ByteArray) = el(0x1F43B675, blocks.fold(n4(0xE7, ms)) { a, b -> a + b })

    private fun seek(at: Int) = el(0x114D9B74, el(0x4DBB, el(0x53AB, byteArrayOf(0x1C, 0x53, 0xBB.toByte(), 0x6B)) + n4(0x53AC, at)))

    private fun point(ms: Int, at: Int) = el(0xBB, n4(0xB3, ms) + el(0xB7, num(0xF7, 2) + n4(0xF1, at)))

    private fun mkv(): File {
        val info = el(0x1549A966, el(0x2AD7B1, byteArrayOf(0x0F, 0x42, 0x40)))
        val tracks = el(0x1654AE6B, track(1, "S_TEXT/ASS", "Signs & Songs") + track(2, "S_TEXT/UTF8", "English"))
        val c1 = cluster(0, block(1, 500, 1000, "0,0,Sign,,0,0,0,,SIGN"), block(2, 1000, 1500, "Hello"), block(2, 5000, 1000, "World"))
        val c2 = cluster(70_000, block(2, 1000, 1000, "Later"))
        val at1 = seek(0).size + info.size + tracks.size
        val at2 = at1 + c1.size
        val body = seek(at2 + c2.size) + info + tracks + c1 + c2 + el(0x1C53BB6B, point(0, at1) + point(70_000, at2))
        return File.createTempFile("eng", ".mkv").apply { writeBytes(el(0x1A45DFA3, txt(0x4282, "matroska")) + el(0x18538067, body)); deleteOnExit() }
    }

    @Test
    fun readsTheEnglishTrackAheadOfPlaybackAndSkipsSigns() {
        val url = mkv().toPath().toUri().toASCIIString()
        assertEquals(2L, EmbeddedEnglish.pick(MkvIndex.head(File(java.net.URI(url)).readBytes())!!.tracks!!)?.number)
        val english = EmbeddedEnglish.open(url)!!
        val first = english.lines(0)!!
        assertEquals(listOf("Hello", "World"), first.map { it.text })
        assertEquals(listOf(1.0 to 2.5, 5.0 to 6.0), first.map { it.start to it.end })
        assertNull(english.lines(20_000))
        assertEquals(listOf("Hello", "World", "Later"), english.lines(65_000)!!.map { it.text })
        assertEquals(listOf("Later"), EmbeddedEnglish.open(url)!!.lines(71_000)!!.map { it.text })
        assertEquals(listOf("Hello", "World", "Later"), EmbeddedEnglish.whole(url)!!.map { it.text })
    }

    @Test
    fun anUntaggedTrackIsEnglishUnlessItsLinesAreJapanese() {
        assertEquals(1L, EmbeddedEnglish.pick(MkvIndex.tracks(track(1, "S_TEXT/ASS", "", null)))?.number)
        fun line(t: String) = io.github.pedrubik2000.kumapie.data.Jimaku.Line(0.0, 1.0, t)
        assertEquals(2, EmbeddedEnglish.english(listOf(line("Hello"), line("World"))).size)
        assertEquals(0, EmbeddedEnglish.english(listOf(line("こんにちは"), line("World"))).size)
    }

    @Test
    fun aSignsTrackLabelledFullSubsDoesNotReplaceVlc() {
        fun line(t: Double) = io.github.pedrubik2000.kumapie.data.Jimaku.Line(t, t + 1, "x")
        val japanese = (0 until 30).map { it * 10.0 }
        assertEquals(false, EmbeddedEnglish.dialogue(listOf(line(5.0), line(250.0)), japanese))
        assertEquals(true, EmbeddedEnglish.dialogue((0 until 25).map { line(it * 10.0 + 1) }, japanese))
    }

    @Test
    fun aStreamCutShortIsRetriedNotDone() {
        val file = mkv()
        val whole = file.readBytes()
        val english = EmbeddedEnglish.open(file.toPath().toUri().toASCIIString())!!
        assertEquals(2, english.lines(0)!!.size)
        file.writeBytes(whole.copyOf(whole.size - 60))
        assertFails { english.lines(65_000) }
        file.writeBytes(whole)
        assertEquals(listOf("Hello", "World", "Later"), english.lines(65_000)!!.map { it.text })
    }
}
