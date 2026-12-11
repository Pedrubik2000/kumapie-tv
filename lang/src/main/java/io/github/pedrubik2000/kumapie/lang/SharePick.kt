package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.i18n.tr
import kumahub.srs.PeerSync
import java.net.URLEncoder

object SharePick {
    enum class From { HERE, PEER, ELSEWHERE }

    fun from(id: String, here: Set<String>, peer: Set<String>): From = when (id) {
        in here -> From.HERE
        in peer -> From.PEER
        else -> From.ELSEWHERE
    }

    fun series(ids: List<String>, next: String?, here: Set<String>): List<String> =
        ids.indexOf(next).takeIf { it >= 0 }?.let { at -> ids.drop(at).filter { it !in here } }.orEmpty()

    fun filePath(id: String, device: String = "") = "/share/file?id=${URLEncoder.encode(id, "UTF-8")}" + if (device.isEmpty()) "" else "&from=${URLEncoder.encode(device, "UTF-8")}"

    fun fileUrl(address: String, id: String, device: String = "") = "http://${address.trim()}${filePath(id, device)}"

    fun badge(meta: SavedEpisodes.Meta): String = meta.label.ifEmpty { meta.device }.ifEmpty { tr("Main kumapie") }

    fun signed(address: String, url: String, me: String, secret: String): Map<String, String> {
        val base = "http://${address.trim()}"
        if (!url.startsWith("$base/share/")) return emptyMap()
        return mapOf("X-Device" to me, "X-Sig" to PeerSync.sign(secret, PeerSync.routeBytes(url.removePrefix(base), ByteArray(0))))
    }
}
