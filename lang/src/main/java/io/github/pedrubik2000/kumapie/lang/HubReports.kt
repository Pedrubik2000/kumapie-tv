package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object HubReports {
    const val ROUTE = "/reports"
    const val PLAYS = "plays"
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault())

    fun add(server: HubServer, dir: () -> File) {
        server.route(ROUTE, HubServer.MAX_BODY) { call ->
            runCatching { save(dir(), call.device, JSONObject(String(call.body, Charsets.UTF_8))) }
                .fold({ HubServer.Reply(200, "{}".toByteArray()) }, { HubServer.Reply(400, (it.message ?: it.toString()).toByteArray()) })
        }
    }

    fun save(dir: File, device: String, o: JSONObject): File {
        val d = File(dir, safe(device)).apply { mkdirs() }
        val name = if (o.optString("kind") == PLAYS) "plays.json"
            else "report-" + stamp.format(Instant.ofEpochMilli(o.optLong("at").takeIf { it > 0 } ?: System.currentTimeMillis())) + ".json"
        return File(d, name).also { write(it, o.toString(2)) }
    }

    fun write(f: File, text: String) {
        val part = File(f.path + ".part").apply { writeText(text) }
        java.nio.file.Files.move(part.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    fun plays(device: String, all: org.json.JSONArray) = JSONObject().put("kind", PLAYS).put("device", device).put("at", System.currentTimeMillis()).put("plays", all)

    fun send(address: String, me: String, secret: String, o: JSONObject): Result<Unit> = runCatching {
        val c = PeerSync.open(address, ROUTE, me, secret, o.toString().toByteArray())
        try {
            if (c.responseCode != 200) throw IOException(c.errorStream?.use { String(it.readBytes()) }.orEmpty().ifEmpty { "the main device answered ${c.responseCode}" })
        } finally { c.disconnect() }
    }

    fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "device" }

    class Outbox(private val dir: File) {
        fun put(o: JSONObject): File {
            dir.mkdirs()
            val now = System.currentTimeMillis()
            val f = generateSequence(0) { it + 1 }.map { File(dir, "$now-${"%04d".format(it)}-${o.optString("kind")}.json") }.first { !it.exists() }
            return f.also { write(it, o.toString()) }
        }

        fun waiting(): List<File> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }

        fun flush(send: (JSONObject) -> Result<Unit>): Int {
            var sent = 0
            for (f in waiting()) {
                val o = runCatching { JSONObject(f.readText()) }.getOrNull() ?: run { f.delete(); null } ?: continue
                if (send(o).isFailure) break
                f.delete()
                sent++
            }
            return sent
        }
    }
}
