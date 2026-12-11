package io.github.pedrubik2000.kumapie.lang

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kumahub.srs.PeerSync
import kumahub.srs.hub.HubServer
import kumahub.srs.hub.HubStore
import java.io.ByteArrayInputStream
import java.io.IOException

class ShareRelay(private val hub: HubStore, private val port: Int = HubServer.PORT, private val waitMs: Int = 2_000) {
    fun others(caller: String?): List<SavedEpisodes.Meta> {
        val asked = hub.peers().filter { it != caller && it != hub.hubName }.mapNotNull { name -> reach(name)?.let { name to it } }
        return runBlocking(Dispatchers.IO) {
            asked.map { (name, at) ->
                async {
                    runCatching { ShareClient.list(at.first, hub.hubName, at.second, "$LIST?$OWN=1", waitMs) }.getOrNull()
                        ?.let { l -> l.episodes.map { it.copy(device = name, label = l.label.ifEmpty { name }) } }.orEmpty()
                }
            }.awaitAll().flatten()
        }
    }

    fun has(device: String) = reach(device) != null

    fun open(device: String, id: String, range: String?): HubServer.Upstream {
        val (address, secret) = reach(device) ?: throw IOException("$device is not paired")
        val c = PeerSync.open(address, SharePick.filePath(id), hub.hubName, secret, from = start(range))
        val code = c.responseCode
        val span = c.getHeaderField("Content-Range")
        if (code !in 200..299) { c.disconnect(); return HubServer.Upstream(code, 0, span, ByteArrayInputStream(ByteArray(0))) }
        return HubServer.Upstream(code, c.contentLengthLong, span, c.inputStream)
    }

    private fun reach(device: String): Pair<String, String>? {
        val ip = hub.addressOf(device)?.takeIf { it.isNotEmpty() } ?: return null
        val secret = hub.secretOf(device) ?: return null
        return (if (':' in ip) "[$ip]:$port" else "$ip:$port") to secret
    }

    companion object {
        const val LIST = "/share/list"
        const val OWN = "own"

        fun start(range: String?): Long = range?.substringAfter("bytes=", "")?.substringBefore('-')?.trim()?.toLongOrNull() ?: 0L
    }
}
