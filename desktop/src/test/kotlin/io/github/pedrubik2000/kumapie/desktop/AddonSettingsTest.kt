package io.github.pedrubik2000.kumapie.desktop

import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import java.net.InetSocketAddress
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class AddonSettingsTest {
    @Test fun editsUseTheSyncedListAndPreserveOtherSources() {
        val settings = Settings(android.content.Context())
        val old = settings.addons
        try {
            val custom = "stremio://example.org/token/manifest.json"
            settings.addons = listOf(Addons.KITSU)
            settings.setAddon(" $custom ", true)
            settings.setAddon("", true)
            repeat(2) { settings.setAddon(Addons.OPENSUBTITLES, true) }
            assertEquals("${Addons.KITSU}\n$custom\n${Addons.OPENSUBTITLES}", settings.prefs.getString("addons", null))
            assertEquals("example.org", addonHost(custom))
            assertEquals("torrentio.strem.fun", addonHost("https://torrentio.strem.fun/sort=seeders|realdebrid=OLD/manifest.json"))
            assertEquals(null, addonHost("not an address"))
            assertEquals(null, addonHost("https://example.org/manifest.json\nhttps://other.org/manifest.json"))
            settings.setAddon(Addons.OPENSUBTITLES, false)
            assertEquals(listOf(Addons.KITSU, custom), settings.addons)
            settings.setAddon(custom, false)
            assertEquals(listOf(Addons.KITSU), settings.addons)
        } finally { settings.addons = old }
    }

    @Test fun findsEnglishForThePlayingEpisodeAndRejectsAnotherCut() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        fun reply(path: String, body: String) {
            server.createContext(path) { ex ->
                val bytes = body.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
        }
        val times = java.util.Random(5).let { r -> (1..200).runningFold(5) { t, _ -> t + 2 + r.nextInt(5) } }
        fun stamp(t: Int) = String.format(Locale.ROOT, "00:%02d:%02d,000", t / 60, t % 60)
        reply("/manifest.json", """{"resources":["subtitles"],"types":["series"]}""")
        reply("/subtitles/series/tt1234567:1:2.json", """{"subtitles":[{"lang":"eng","url":"$base/sub.srt"}]}""")
        reply("/sub.srt", times.mapIndexed { i, t -> "${i + 1}\n${stamp(t)} --> ${stamp(t + 1)}\nHello" }.joinToString("\n\n"))
        server.start()
        try {
            val prefs = Settings(android.content.Context()).prefs
            val backend = StreamBackend(Addons(listOf("$base/manifest.json"), prefs), prefs, mapOf("id" to "tt1234567:1:2"))
            val starts = times.map(Int::toDouble)
            assertEquals("Hello", backend.translations(times.last() * 1000L) { starts }.firstOrNull()?.text)
            assertTrue(backend.translations(times.last() * 2000L) { starts }.isEmpty())
        } finally { server.stop(0) }
    }
}
