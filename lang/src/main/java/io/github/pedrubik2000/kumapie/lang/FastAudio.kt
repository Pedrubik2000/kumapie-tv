package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import kumahub.srs.PeerSync
import org.json.JSONObject
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean

class FastAudio(dir: File) : Closeable {
    class Clip(val source: String, val name: String, val reading: String?, val path: String, val mime: Int, val offset: Long, val length: Long, val id: Int = -1)

    private val manifest = JSONObject(File(dir, MANIFEST).readText())
    val version: String = manifest.getString("bundleVersion")
    private val sources = manifest.getJSONArray("sources").let { a -> List(a.length()) { a.getJSONObject(it).getString("id") } }
    private val names = manifest.getJSONArray("sources").let { a -> List(a.length()) { a.getJSONObject(it).optString("display", sources[it]) } }
    private val index = RandomAccessFile(File(dir, manifest.getString("lookupFile")), "r").use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()) }.order(ByteOrder.LITTLE_ENDIAN)

    init {
        if (String(ByteArray(8).also { index.duplicate().get(it) }, Charsets.US_ASCII) != "YAFIDX1\u0000" || index.getInt(8) != 1) throw IOException("not a fast audio index")
    }

    private val terms = index.getLong(16)
    private val clips = index.getLong(32)
    private val fanout = index.getLong(40).toInt()
    private val termsAt = index.getLong(48).toInt()
    private val recordsAt = index.getLong(56).toInt()
    private val audioAt = index.getLong(64).toInt()
    private val stringsAt = index.getLong(72).toInt()
    private val pack = RandomAccessFile(File(dir, manifest.getString("packFile")), "r")

    fun lookup(term: String, reading: String? = null): List<Clip> {
        val key = term.toByteArray()
        val hash = hash(key)
        val b = (hash ushr 48).toInt()
        var lo = u32(fanout + 4 * b)
        var hi = u32(fanout + 4 * (b + 1))
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (java.lang.Long.compareUnsigned(index.getLong(termAt(mid)), hash) < 0) lo = mid + 1 else hi = mid
        }
        val out = ArrayList<Clip>()
        while (lo < terms && index.getLong(termAt(lo)) == hash) {
            val t = termAt(lo++)
            if (!bytes(u32(t + 8), u32(t + 12)).contentEquals(key)) continue
            val first = u32(t + 16)
            for (r in first until first + u32(t + 20)) {
                val p = recordsAt + 32 * r.toInt()
                val got = string(p)
                if (!reading.isNullOrEmpty() && got != null && got != reading) continue
                val id = u32(p + 24).toInt()
                val a = audioAt + 40 * id
                out += Clip(sources[index.getShort(p + 28).toInt()], string(p + 16).orEmpty(), got, string(a + 16).orEmpty(),
                    index.get(a + 34).toInt(), index.getLong(a), index.getLong(a + 8), id)
            }
        }
        return out
    }

    fun clip(id: Int): Clip? {
        if (id < 0 || id >= clips) return null
        val a = audioAt + 40 * id
        val s = index.getShort(a + 32).toInt()
        return Clip(sources.getOrElse(s) { "" }, names.getOrElse(s) { "" }, null, string(a + 16).orEmpty(), index.get(a + 34).toInt(), index.getLong(a), index.getLong(a + 8), id)
    }

    fun bytes(c: Clip): ByteArray {
        val b = ByteBuffer.allocate(c.length.toInt())
        while (b.hasRemaining()) if (pack.channel.read(b, c.offset + b.position()) < 0) throw EOFException()
        return b.array()
    }

    override fun close() = pack.close()

    private fun termAt(i: Long) = termsAt + 24 * i.toInt()
    private fun u32(at: Int) = index.getInt(at).toLong() and 0xFFFFFFFFL
    private fun bytes(off: Long, len: Long) = ByteArray(len.toInt()).also { index.duplicate().apply { position(stringsAt + off.toInt()) }.get(it) }
    private fun string(at: Int): String? = u32(at).takeIf { it != 0xFFFFFFFFL }?.let { String(bytes(it, u32(at + 4))) }

    companion object {
        const val MANIFEST = "manifest.json"
        const val ROUTE = "/share/audio"
        val FILES = listOf("lookup.bin", "audio.pack")
        private val taking = AtomicBoolean()

        fun hash(b: ByteArray): Long = TermHash.hash(b)

        fun dir(context: Context) = File(context.getExternalFilesDir(null) ?: context.filesDir, "models/ja-audio-fast")

        fun manifest(dir: File): JSONObject? = runCatching { JSONObject(File(dir, MANIFEST).readText()) }.getOrNull()

        fun file(dir: File, name: String): File? {
            val m = manifest(dir) ?: return null
            return when (name) {
                MANIFEST -> File(dir, MANIFEST)
                FILES[0] -> File(dir, m.getString("lookupFile"))
                FILES[1] -> File(dir, m.getString("packFile"))
                else -> null
            }?.takeIf { it.isFile }
        }

        fun size(dir: File): Long = FILES.sumOf { file(dir, it)?.length() ?: 0L }

        fun take(dir: File, address: String, me: String, secret: String, size: Long, progress: (Long, Long) -> Unit) {
            if (!taking.compareAndSet(false, true)) throw IOException("already taking the word audio")
            try { takeNow(dir, address, me, secret, size, progress) } finally { taking.set(false) }
        }

        private fun takeNow(dir: File, address: String, me: String, secret: String, size: Long, progress: (Long, Long) -> Unit) {
            fun open(name: String, version: String, from: Long) = PeerSync.open(address, "$ROUTE?file=$name&v=$version", me, secret, from = from)
            val text = open(MANIFEST, "", 0).let { c -> try { if (c.responseCode != 200) throw IOException("answered ${c.responseCode}"); c.inputStream.use { String(it.readBytes()) } } finally { c.disconnect() } }
            val want = JSONObject(text).let { listOf(it.optLong("lookupBytes", -1), it.optLong("packBytes", -1)) }
            if (want.any { it < 0 }) throw IOException("the other device's word audio is too old")
            val version = JSONObject(text).getString("bundleVersion")
            if (!Regex("[0-9a-f]{16}").matches(version)) throw IOException("bad version $version")
            val stage = File(dir.parentFile, "${dir.name}.take/$version").apply { mkdirs() }
            stage.parentFile!!.listFiles()?.filter { it.name != version }?.forEach { it.deleteRecursively() }
            dir.mkdirs()
            if (dir.usableSpace < size - FILES.sumOf { File(stage, it).length() } + ShareClient.MIN_FREE) throw NotEnoughSpace()
            var done = 0L
            for (name in FILES) {
                val part = File(stage, name)
                var have = part.length()
                val c = open(name, version, have)
                try {
                    val code = c.responseCode
                    if (code == 416 && have > 0) { done += have; continue }
                    if (code !in 200..299) throw IOException("$name answered $code")
                    if (code != 206) have = 0
                    FileOutputStream(part, have > 0).use { out ->
                        c.inputStream.use { input ->
                            val buf = ByteArray(64 shl 10)
                            while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); have += n; progress(done + have, size) }
                        }
                    }
                    done += have
                } finally { c.disconnect() }
            }
            if (FILES.zip(want).any { (f, n) -> File(stage, f).length() != n }) { stage.deleteRecursively(); throw IOException("the word audio arrived with the wrong size") }
            val m = JSONObject(text).put("lookupFile", "versions/$version/${FILES[0]}").put("packFile", "versions/$version/${FILES[1]}")
            val into = File(dir, "versions/$version").apply { deleteRecursively(); mkdirs() }
            FILES.forEach { if (!File(stage, it).renameTo(File(into, it))) throw IOException("couldn't move $it into place") }
            val tmp = File(dir, "$MANIFEST.tmp").apply { writeText(m.toString()) }
            Files.move(tmp.toPath(), File(dir, MANIFEST).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            File(dir, "versions").listFiles()?.filter { it.name != version }?.forEach { it.deleteRecursively() }
            stage.parentFile!!.deleteRecursively()
        }
    }
}
