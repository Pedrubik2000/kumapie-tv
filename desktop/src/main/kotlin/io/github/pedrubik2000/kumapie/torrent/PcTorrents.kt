package io.github.pedrubik2000.kumapie.torrent

import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

object TorrentEngine {
    const val NO_PEERS_MS = 90_000L
    const val STALL_MS = 60_000L
    private const val UPLOAD_BYTES_PER_S = 50_000
    private const val CONNECTIONS = 50
    private const val POLL_MS = 500L
    private const val PORT_WAIT_S = 10L
    private const val BINARY = "torrsrv.exe"

    private val slot = Slot<Sidecar> { car -> Thread(car::stop, "torrsrv-stop").apply { isDaemon = true }.start() }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { slot.takeAll()?.stop() })
    }

    fun megabytes(bytes: Long): String =
        if (bytes >= 1L shl 30) String.format(Locale.ROOT, "%.1f GB", bytes / 1073741824.0) else String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)

    suspend fun open(owner: Any, ref: TorrentRef, cache: File, binary: File = find(), step: (String) -> Unit = {}): TorrentStream = withContext(Dispatchers.IO) {
        val gen = slot.claim(owner)
        step(tr("Finding peers…"))
        val car = spawn(ref, cache, binary)
        if (!slot.offer(gen, car)) throw CancellationException("superseded")
        try {
            stream(car, ref, step)
        } catch (e: Throwable) {
            slot.drop(car)
            throw e
        }
    }

    fun release(owner: Any) = slot.release(owner)

    fun sweep(cache: File) {
        if (!slot.busy()) File(cache, "torrent").deleteRecursively()
    }

    private fun find(): File = listOfNotNull(System.getProperty("compose.application.resources.dir"), *System.getProperty("java.library.path").orEmpty().split(File.pathSeparator).toTypedArray())
        .map { File(it, BINARY) }.firstOrNull { it.isFile } ?: throw TorrentException(tr("The torrent engine did not start."))

    private fun spawn(ref: TorrentRef, cache: File, binary: File): Sidecar {
        val dir = File(cache, "torrent/${UUID.randomUUID()}").apply { mkdirs() }
        val token = UUID.randomUUID().toString()
        val cap = TorrentPlan.cap(true, cache.usableSpace)
        val process = ProcessBuilder(binary.path, "-dir", dir.path, "-cap", cap.toString(), "-hash", ref.hash, "-token", token,
            "-upload", UPLOAD_BYTES_PER_S.toString(), "-conns", CONNECTIONS.toString(), "-tr", ref.trackers.joinToString(","), *(if (System.getenv("KUMAPIE_TORRENT_LOCAL") == "1") arrayOf("-local") else emptyArray()))
            .redirectError(File(cache, "torrsrv.log")).start()
        try {
            val first = FutureTask { process.inputStream.bufferedReader().readLine().orEmpty() }
            Thread(first, "torrsrv-port").apply { isDaemon = true }.start()
            val port = first.get(PORT_WAIT_S, TimeUnit.SECONDS).removePrefix("PORT ").trim().toIntOrNull()
                ?: throw TorrentException(tr("The torrent engine did not start."))
            return Sidecar(process, port, token, dir)
        } catch (e: Throwable) {
            process.destroy()
            process.waitFor(PORT_WAIT_S, TimeUnit.SECONDS)
            dir.deleteRecursively()
            throw if (e is TorrentException) e else TorrentException(tr("The torrent engine did not start.")).also { it.initCause(e) }
        }
    }

    private suspend fun stream(car: Sidecar, ref: TorrentRef, step: (String) -> Unit): TorrentStream {
        val deadline = System.currentTimeMillis() + NO_PEERS_MS
        var s = car.status()
        while (!s.optBoolean("hasInfo")) {
            coroutineContext.ensureActive()
            if (!car.alive) throw TorrentException(tr("The torrent engine did not start."))
            val peers = s.optInt("peers")
            if (System.currentTimeMillis() > deadline) {
                val none = peers == 0
                throw TorrentException(if (none) tr("No peers found for this video. Try another source.") + " " + tr("If you clicked Cancel when Windows asked about torrsrv, allow it in Windows Security > Firewall > Allow an app.") else tr("Found peers but they sent nothing. Try another source."),
                    if (none) TorrentFault.NO_PEERS else TorrentFault.STALLED)
            }
            step(tr("Finding peers…") + if (peers > 0) " · " + peerCount(peers) else "")
            delay(POLL_MS)
            s = car.status()
        }
        val files = car.status(files = true).optJSONArray("files")
        val count = files?.length() ?: 0
        val names = (0 until count).map { files?.optJSONObject(it)?.optString("name").orEmpty() }
        val sizes = (0 until count).map { files?.optJSONObject(it)?.optLong("size") ?: 0L }
        val index = TorrentPlan.pick(names, sizes, ref.index)
        if (index < 0) throw TorrentException(tr("This torrent has no video file."))
        val need = TorrentStatus.startNeed(sizes[index])
        val head = TorrentStream(ref, car, index, sizes[index])
        val warmed = AtomicLong()
        val failed = AtomicReference<Throwable>()
        Thread {
            runCatching { java.net.URL(head.url + "&ra=$need").openStream().use { warm(it, need, warmed) } }.onFailure(failed::set)
        }.apply { isDaemon = true; name = "torrsrv-warm" }.start()
        val stall = Stall(STALL_MS, System.currentTimeMillis())
        while (true) {
            coroutineContext.ensureActive()
            if (!car.alive) throw TorrentException(tr("The torrent engine did not start."))
            s = car.status()
            val ahead = warmed.get()
            if (ahead >= need) break
            failed.get()?.let { throw TorrentException(tr("Found peers but they sent nothing. Try another source."), TorrentFault.STALLED).apply { initCause(it) } }
            if (stall.stuck(System.currentTimeMillis(), ahead, s.optLong("rate"))) throw TorrentException(tr("Found peers but they sent nothing. Try another source."), TorrentFault.STALLED)
            val d = TorrentStatus(TorrentPhase.DOWNLOADING, peers = s.optInt("peers"), rate = s.optLong("rate"), have = ahead, need = need, ahead = ahead, size = sizes[index])
            step(tr("Downloading %1\$d%% · %2\$s/s", d.percent, megabytes(d.rate)) + " · " + peerCount(d.peers))
            delay(POLL_MS)
        }
        return head
    }
}

class Slot<T : Any>(private val stop: (T) -> Unit) {
    private var gen = 0
    private var owner: Any? = null
    private var item: T? = null

    @Synchronized fun claim(by: Any): Int {
        item?.let(stop)
        item = null
        owner = by
        return ++gen
    }

    @Synchronized fun offer(g: Int, t: T): Boolean {
        if (g != gen) { stop(t); return false }
        item = t
        return true
    }

    @Synchronized fun release(by: Any) {
        if (owner !== by) return
        gen++
        owner = null
        item?.let(stop)
        item = null
    }

    @Synchronized fun drop(t: T) {
        if (item === t) item = null
        stop(t)
    }

    @Synchronized fun takeAll(): T? = item.also { gen++; item = null }

    @Synchronized fun busy(): Boolean = item != null
}

fun warm(input: InputStream, need: Long, read: AtomicLong) {
    val buf = ByteArray(1 shl 16)
    while (read.get() < need) {
        val n = input.read(buf, 0, minOf(buf.size.toLong(), need - read.get()).toInt())
        if (n < 0) return
        read.addAndGet(n.toLong())
    }
}

class Stall(private val windowMs: Long, start: Long) {
    private var best = -1L
    private var moved = start
    private var grew = start

    fun stuck(now: Long, ahead: Long, rate: Long): Boolean {
        if (ahead > best) { best = ahead; grew = now; moved = now } else if (rate > 0) moved = now
        return now - moved > windowMs || now - grew > 3 * windowMs
    }
}
