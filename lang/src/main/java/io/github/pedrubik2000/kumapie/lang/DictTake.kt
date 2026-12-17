package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.PeerSync
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.zip.ZipInputStream

object DictTake {
    fun missing(mine: List<YomitanDictionaries.Dict>, theirs: List<ShareClient.Dict>): List<ShareClient.Dict> =
        theirs.filter { t ->
            val url = t.extra?.optString("indexUrl")?.takeIf { it.isNotBlank() }
            t.extra != null && mine.none { it.folder == t.folder || it.title == t.title || (url != null && it.indexUrl == url) }
        }

    fun take(dicts: YomitanDictionaries, address: String, me: String, secret: String, d: ShareClient.Dict, theirs: List<ShareClient.Dict>, progress: (Long, Long) -> Unit) {
        val meta = DictJson.fromJson(d.extra ?: throw IOException("no details for ${d.title}"))
        if (d.folder.isEmpty() || d.folder == "." || d.folder == ".." || '/' in d.folder || '\\' in d.folder) throw IOException("bad folder ${d.folder}")
        val stage = File(dicts.base, ".take-${d.folder}").apply { deleteRecursively(); mkdirs() }
        val c = PeerSync.open(address, "/share/dict?folder=${URLEncoder.encode(d.folder, "UTF-8")}", me, secret)
        try {
            if (c.responseCode != 200) throw IOException("answered ${c.responseCode}")
            var got = 0L
            ZipInputStream(c.inputStream.buffered()).use { z ->
                generateSequence { z.nextEntry }.filterNot { it.isDirectory }.forEach { e ->
                    val out = File(stage, e.name).canonicalFile
                    if (!out.path.startsWith(stage.canonicalPath + File.separator)) throw IOException("bad entry ${e.name}")
                    out.parentFile!!.mkdirs()
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 shl 10)
                        while (true) { val n = z.read(buf); if (n < 0) break; o.write(buf, 0, n); got += n; progress(got, d.size) }
                    }
                }
            }
            if (got == 0L) throw IOException("empty answer")
            val dest = File(dicts.base, d.folder).apply { deleteRecursively() }
            if (!stage.renameTo(dest)) throw IOException("couldn't move ${d.folder} into place")
            dicts.addCopied(meta) { l -> placeLikeThem(l, meta, d, theirs) }
        } finally { c.disconnect(); stage.deleteRecursively() }
    }

    fun placeLikeThem(l: List<YomitanDictionaries.Dict>, mine: YomitanDictionaries.Dict, d: ShareClient.Dict, theirs: List<ShareClient.Dict>): Int {
        val before = theirs.takeWhile { it.folder != d.folder }.map { it.title }.toSet()
        val same = l.filter { it.lang == mine.lang && !it.hidden }
        return same.lastOrNull { it.title in before }?.let { l.indexOf(it) + 1 } ?: same.firstOrNull()?.let(l::indexOf) ?: l.size
    }
}
