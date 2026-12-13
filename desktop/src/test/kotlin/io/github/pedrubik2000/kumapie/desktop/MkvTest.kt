package io.github.pedrubik2000.kumapie.desktop

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class MkvTest {
    private fun vint(n: Int): ByteArray = if (n < 127) byteArrayOf((0x80 or n).toByte()) else byteArrayOf((0x40 or (n shr 8)).toByte(), n.toByte())

    private fun el(id: Long, body: ByteArray): ByteArray {
        val idBytes = generateSequence(id) { it shr 8 }.takeWhile { it > 0 }.map { it.toByte() }.toList().reversed().toByteArray()
        return idBytes + vint(body.size) + body
    }

    private fun num(id: Long, v: Int) = el(id, byteArrayOf(v.toByte()))
    private fun txt(id: Long, s: String) = el(id, s.toByteArray())

    private fun track(n: Int, codec: String, lang: String, header: String? = null) =
        el(0xAE, num(0xD7, n) + num(0x83, 17) + txt(0x86, codec) + txt(0x22B59C, lang) + (header?.let { el(0x63A2, it.toByteArray()) } ?: ByteArray(0)))

    private fun block(track: Int, rel: Int, duration: Int, text: String) =
        el(0xA0, el(0xA1, vint(track) + byteArrayOf((rel shr 8).toByte(), rel.toByte(), 0) + text.toByteArray()) + el(0x9B, byteArrayOf((duration shr 8).toByte(), duration.toByte())))

    private fun mkv(): File {
        val header = "[Script Info]\nScriptType: v4.00+\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
        val tracks = el(0x1654AE6B, track(1, "S_TEXT/UTF8", "eng") + track(2, "S_TEXT/ASS", "jpn", header) + el(0xAE, num(0xD7, 3) + num(0x83, 1) + txt(0x86, "V_MPEG4/ISO/AVC")))
        val cluster = el(0x1F43B675, el(0xE7, byteArrayOf(0x03, 0xE8.toByte())) + el(0xA3, vint(3) + byteArrayOf(0, 0, 0x80.toByte(), 1, 2, 3)) +
            block(1, 0, 1500, "Hello there") + block(2, 500, 2000, "0,0,Default,,0,0,0,,{\\i1}こんにちは\\N世界") + block(2, 3000, 1000, "1,0,Default,,0,0,0,,元気ですか"))
        val info = el(0x1549A966, el(0x2AD7B1, byteArrayOf(0x0F, 0x42, 0x40)))
        val out = ByteArrayOutputStream()
        out.write(el(0x1A45DFA3, txt(0x4282, "matroska")))
        out.write(el(0x18538067, info + tracks + cluster))
        return File.createTempFile("mkv", ".mkv").apply { writeBytes(out.toByteArray()); deleteOnExit() }
    }

    @Test
    fun readsTextTracksAndSkipsVideo() {
        val tracks = Mkv.read(mkv())
        assertEquals(listOf("S_TEXT/UTF8" to "eng", "S_TEXT/ASS" to "jpn"), tracks.map { it.codec to it.lang })
        assertEquals(listOf(1000L), tracks[0].cues.map { it.start })
        assertEquals(listOf(1500L, 4000L), tracks[1].cues.map { it.start })
        assertEquals(listOf(2000L, 1000L), tracks[1].cues.map { it.duration })
    }

    @Test
    fun japaneseTrackBecomesLines() {
        val video = mkv()
        val lines = LocalFiles.subtitles(video.toPath().toUri().toASCIIString())!!
        assertEquals(listOf("こんにちは 世界", "元気ですか"), lines.map { it.text })
        assertEquals(1.5, lines[0].start)
        assertEquals(3.5, lines[0].end)
    }

    @Test
    fun englishOnlyTrackIsNotUsed() {
        val data = el(0x18538067, el(0x1654AE6B, track(1, "S_TEXT/UTF8", "eng")) + el(0x1F43B675, el(0xE7, byteArrayOf(0)) + block(1, 0, 1000, "Hello there")))
        val f = File.createTempFile("eng", ".mkv").apply { writeBytes(data); deleteOnExit() }
        assertEquals(null, LocalFiles.subtitles(f.toPath().toUri().toASCIIString()))
    }

    private val clusterId = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75)

    private fun file(body: ByteArray) = File.createTempFile("mkv", ".mkv").apply { writeBytes(el(0x18538067, el(0x1654AE6B, track(1, "S_TEXT/UTF8", "eng")) + body)); deleteOnExit() }

    @Test
    fun anUnknownSizeClusterIsReadWithoutRecursing() {
        val clusters = (0 until 3).fold(ByteArray(0)) { acc, i -> acc + clusterId + byteArrayOf(0xFF.toByte()) + el(0xE7, byteArrayOf(i.toByte())) + block(1, 0, 500, "Line $i") }
        val cues = Mkv.read(file(clusters)).single().cues
        assertEquals(listOf(0L, 1L, 2L), cues.map { it.start })
    }

    @Test
    fun aLyingSizeKeepsWhatWasReadAndStops() {
        val lie = byteArrayOf(0xA3.toByte(), 0x4F, 0x88.toByte()) + vint(9) + ByteArray(10)
        val cues = Mkv.read(file(clusterId + byteArrayOf(0xFF.toByte()) + el(0xE7, byteArrayOf(0)) + block(1, 0, 500, "Hello") + lie)).single().cues
        assertEquals(listOf("Hello"), cues.map { String(it.data) })
    }

    @Test
    fun anUnknownSizeBlockIsMalformedAndEndsTheRead() {
        val bad = byteArrayOf(0xA3.toByte(), 0xFF.toByte()) + vint(1) + ByteArray(8)
        val cues = Mkv.read(file(clusterId + byteArrayOf(0xFF.toByte()) + el(0xE7, byteArrayOf(0)) + block(1, 0, 500, "Hello") + bad + block(1, 0, 500, "After"))).single().cues
        assertEquals(listOf("Hello"), cues.map { String(it.data) })
    }
}
