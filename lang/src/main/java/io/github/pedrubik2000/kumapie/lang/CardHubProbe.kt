package io.github.pedrubik2000.kumapie.lang

fun hubTakesCards(address: String, device: String, secret: String, log: (String) -> Unit = {}): Boolean = runCatching {
    kumahub.srs.PeerSync.open(address, "/media/put", device, secret, ByteArray(0)).run { try { responseCode == 400 } finally { disconnect() } }
}.getOrDefault(false).also { log("cards: hub $address takes cards: $it") }
