package io.github.pedrubik2000.kumapie.torrent

import java.io.IOException

class TorrentException(message: String, val fault: TorrentFault = TorrentFault.OTHER) : IOException(message)

class TorrentStream(val ref: TorrentRef, val sidecar: kumahub.torrent.TorrSrv, val index: Int, val size: Long) {
    val url: String get() = sidecar.url(index)
}
