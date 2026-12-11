package io.github.pedrubik2000.kumapie.lang

import android.util.Log
import kumahub.srs.PeerSync
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.concurrent.thread

object AudioSources {
    const val KEY = "audio_sources"
    const val PACK = "pack"
    const val HUB = "hub"
    const val JPOD = "jpod"
    const val VOICEVOX = "voicevox"
    val ALL = listOf(PACK, HUB, JPOD, VOICEVOX)
    const val ROUTE = "/share/word-audio"
    const val PORT = 5050
    const val JPOD_NAME = "JapanesePod101"
    private const val HUB_WAIT_MS = 1_500
    private const val NO_JPOD_SIZE = 52288
    private const val MAX_CLIPS = 8
    private val none = ByteArray(0)

    class Candidate(val name: String, val ext: String, val bytes: () -> ByteArray?)

    fun read(value: String?): List<Pair<String, Boolean>> {
        val got = value.orEmpty().split(',').map { it.trim() }.filter { it.removePrefix("-") in ALL }
            .map { it.removePrefix("-") to !it.startsWith("-") }.distinctBy { it.first }
        return got + ALL.filter { id -> got.none { it.first == id } }.map { it to true }
    }

    fun write(list: List<Pair<String, Boolean>>): String = list.joinToString(",") { (id, on) -> if (on) id else "-$id" }

    fun on(value: String?): List<String> = read(value).filter { it.second }.map { it.first }

    fun move(value: String?, id: String, by: Int): String {
        val list = read(value).toMutableList()
        val i = list.indexOfFirst { it.first == id }
        if (i >= 0 && i + by in list.indices) java.util.Collections.swap(list, i, i + by)
        return write(list)
    }

    fun set(value: String?, id: String, on: Boolean): String = write(read(value).map { if (it.first == id) id to on else it })

    fun gather(order: List<String>, sources: Map<String, () -> List<Candidate>>, all: Boolean): List<Candidate> {
        val out = ArrayList<Candidate>()
        for (id in order) {
            out += runCatching { sources[id]?.invoke() }.getOrNull().orEmpty()
            if (!all && out.isNotEmpty()) return out.take(1)
        }
        return out
    }

    private var open: Triple<File, Long, FastAudio>? = null

    @Synchronized fun pack(dir: File): FastAudio? {
        val stamp = File(dir, FastAudio.MANIFEST).lastModified()
        open?.takeIf { it.first == dir && it.second == stamp && stamp != 0L }?.let { return it.third }
        open?.third?.close()
        open = null
        if (stamp == 0L) return null
        return runCatching { FastAudio(dir) }.getOrNull()?.also { open = Triple(dir, stamp, it) }
    }

    private fun tries(expression: String, reading: String) = buildList {
        if (reading.isNotBlank()) add(expression to reading)
        add(expression to "")
        if (reading.isNotBlank() && reading != expression) add(reading to "")
    }

    fun pick(f: FastAudio, expression: String, reading: String): List<FastAudio.Clip> {
        if (expression.isBlank()) return emptyList()
        val out = LinkedHashMap<String, FastAudio.Clip>()
        for ((t, r) in tries(expression, reading)) for (c in f.lookup(t, r)) {
            if (out.size < MAX_CLIPS && (r.isEmpty() || c.reading != null) && (t != expression || reading.isBlank() || c.reading == null || c.reading == reading)) out.putIfAbsent(c.source + "/" + c.path, c)
        }
        return out.values.toList()
    }

    fun ext(c: FastAudio.Clip) = c.path.substringAfterLast('.', "opus")

    fun mime(c: FastAudio.Clip) = when (ext(c).lowercase()) {
        "mp3" -> "audio/mpeg"
        "opus", "ogg", "oga" -> "audio/ogg"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> "application/octet-stream"
    }

    fun packCandidates(f: FastAudio?, expression: String, reading: String): List<Candidate> =
        f?.let { pick(it, expression, reading).map { c -> Candidate(c.name, ext(c)) { f.bytes(c) } } }.orEmpty()

    fun jpod(expression: String, reading: String): ByteArray? = runCatching {
        val url = "https://assets.languagepod101.com/dictionary/japanese/audiomp3.php?kanji=" + URLEncoder.encode(expression, "UTF-8") +
            if (reading.isNotBlank()) "&kana=" + URLEncoder.encode(reading, "UTF-8") else ""
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        try {
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.use { it.readBytes() }.takeIf { it.size > 1000 && it.size != NO_JPOD_SIZE }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun jpodCandidates(expression: String, reading: String): List<Candidate> =
        listOfNotNull(jpod(expression, reading)?.let { b -> Candidate(JPOD_NAME, "mp3") { b } })

    private fun ask(address: String, path: String, me: String, secret: String): ByteArray? = runCatching {
        val c = PeerSync.open(address, path, me, secret).apply { connectTimeout = HUB_WAIT_MS; readTimeout = HUB_WAIT_MS }
        try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
    }.getOrNull()

    private fun wordQuery(expression: String, reading: String) =
        "$ROUTE?term=" + URLEncoder.encode(expression, "UTF-8") + "&reading=" + URLEncoder.encode(reading, "UTF-8")

    fun hubBest(address: String, me: String, secret: String, expression: String, reading: String): List<Candidate> =
        listOfNotNull(ask(address, wordQuery(expression, reading), me, secret)?.let { b -> Candidate(HUB, sniff(b)) { b } })

    fun hubCandidates(address: String, me: String, secret: String, expression: String, reading: String): List<Candidate> {
        val list = ask(address, wordQuery(expression, reading) + "&list=1", me, secret) ?: return emptyList()
        val a = JSONArray(String(list))
        return List(a.length()) { a.getJSONObject(it) }.map { o -> Candidate(o.getString("name"), o.optString("ext", "opus")) { ask(address, o.getString("url"), me, secret) } }
    }

    fun sniff(b: ByteArray) = if (b.size >= 4 && String(b, 0, 4, Charsets.ISO_8859_1) == "OggS") "opus" else "mp3"

    fun hub(dir: File?, q: Map<String, String>): Pair<Int, ByteArray> {
        val f = dir?.let(::pack) ?: return 404 to none
        q["id"]?.let { id ->
            if (q["v"] != f.version) return 409 to none
            return id.toIntOrNull()?.let(f::clip)?.let { 200 to f.bytes(it) } ?: (404 to none)
        }
        val clips = pick(f, q["term"].orEmpty(), q["reading"].orEmpty())
        if (q["list"] == "1") return 200 to JSONArray(clips.map { JSONObject().put("name", it.name).put("ext", ext(it)).put("url", "$ROUTE?id=${it.id}&v=${f.version}") }).toString().toByteArray()
        return clips.firstOrNull()?.let { 200 to f.bytes(it) } ?: (404 to none)
    }

    fun yomitan(dir: File?, target: String, on: Boolean = true, base: String = "http://127.0.0.1:$PORT"): Triple<Int, String, ByteArray> {
        val path = target.substringBefore('?')
        val q = runCatching {
            target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
                .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
        }.getOrElse { return Triple(400, "text/plain", none) }
        val f = dir?.takeIf { on }?.let(::pack)
        val clip = Regex("/v/([^/]+)/audio/(\\d+)").matchEntire(path)
        return when {
            clip != null -> f?.takeIf { it.version == clip.groupValues[1] }?.clip(clip.groupValues[2].toIntOrNull() ?: -1)
                ?.let { Triple(200, mime(it), f.bytes(it)) } ?: Triple(404, "text/plain", none)
            path == "/" -> {
                val clips = f?.let { pick(it, q["term"].orEmpty(), q["reading"].orEmpty()) }.orEmpty()
                val list = JSONArray(clips.map { JSONObject().put("name", it.name).put("url", "$base/v/${f!!.version}/audio/${it.id}") })
                Triple(200, "application/json", JSONObject().put("type", "audioSourceList").put("audioSources", list).toString().toByteArray())
            }
            else -> Triple(404, "text/plain", none)
        }
    }

    private var server: ServerSocket? = null

    @Synchronized fun serve(dir: File, port: Int = PORT, on: () -> Boolean = { true }): Int? {
        server?.let { return it.localPort }
        val s = runCatching { ServerSocket(port, 16, InetAddress.getByName("127.0.0.1")) }
            .getOrElse { Log.w("kumapie", "word audio server: port $port: $it"); return null }
        server = s
        thread(isDaemon = true, name = "word-audio-$port") {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { c.use { runCatching { answer(it, dir, on()) } } }
            }
        }
        return s.localPort
    }

    @Synchronized fun stop() { server?.close(); server = null }

    private fun answer(c: Socket, dir: File, on: Boolean) {
        c.soTimeout = 5_000
        val input = c.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val first = input.readLine().orEmpty().split(' ')
        generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.count()
        val (status, type, body) = if (first.size >= 2 && first[0] == "GET") yomitan(dir, first[1], on) else Triple(405, "text/plain", none)
        c.getOutputStream().apply {
            write("HTTP/1.1 $status X\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n".toByteArray())
            write(body)
            flush()
        }
    }
}
