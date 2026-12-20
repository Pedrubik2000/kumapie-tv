package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.ui.browseLimit
import android.content.Context
import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SetupParts
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.LibraryFilters
import io.github.pedrubik2000.kumapie.ui.LibrarySort
import io.github.pedrubik2000.kumapie.ui.library
import kumahub.setup.SetupCopy
import kumahub.setup.SetupHost
import kumahub.srs.PeerSync
import org.json.JSONObject
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopShowsTest {
    private val settings = Settings(Context())

    @AfterTest
    fun clear() { settings.prefs.edit().clear().apply() }

    @Test
    fun limitsAreIndependentAndUnratedTitlesStay() {
        settings.library = LibraryFilters(inProgress = true, limit = 2, sort = LibrarySort.EASIEST)
        settings.browseLimit = 3
        val reopened = Settings(Context())
        assertEquals(1, reopened.prefs.getInt("library_sort", -1))
        assertTrue(reopened.library.inProgress)
        val average = TitleDifficulty(2.5, 1, null, null)
        assertFalse(withinLimit(average, reopened.library.limit))
        assertTrue(withinLimit(average, reopened.browseLimit))
        assertTrue(withinLimit(null, 1))
        assertTrue(withinLimit(average, 0))
    }

    @Test
    fun automaticPrefersBackdropAndClearsOverride() {
        val choices = pictureChoices(listOf(Backdrops.Choice("kitsu", "cover"), Backdrops.Choice("backdrop", "wide"),
            Backdrops.Choice("anilist", "wide")), "fallback")
        assertEquals(listOf("auto", "kitsu", "backdrop"), choices.map { it.kind })
        assertEquals("wide", choices.first().url)
        Backdrops.choose(Context(), "kitsu:42", "cover")
        assertEquals("cover", Backdrops.chosen(Context(), "kitsu:42"))
        Backdrops.choose(Context(), "kitsu:42", null)
        assertEquals(null, Backdrops.chosen(Context(), "kitsu:42"))
    }

    @Test
    fun setupPairsAndCopiesEveryGroup() {
        val host = SetupHost()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val values = mapOf("anilist_token" to "token", "anilist_viewer" to "viewer", "jimaku_key" to "key",
            "rd_token" to "video", "addons" to "addon", "plain_words" to false, "anki_source" to "anki",
            "anki_decks_ja" to "deck", "jiten_choice_ja" to "words", "learning" to setOf("ja"), "ui_lang" to "en")
        var secret = ""
        var code = ""
        server.createContext("/pair") { x ->
            val request = JSONObject(x.requestBody.bufferedReader().readText())
            val pub = request.getString("pub")
            val first = secret.isEmpty()
            secret = request.getString("secret")
            if (first) {
                host.grant(request.getString("device"), pub)
                code = PeerSync.code(secret, pub)
            }
            val body = JSONObject().put("device", "main").put("setup", true).toString().toByteArray()
            x.sendResponseHeaders(if (first) 202 else 200, body.size.toLong())
            x.responseBody.use { it.write(body) }
        }
        server.createContext("/setup") { x ->
            val reply = host.serve(listOf(secret), x.requestHeaders.getFirst("X-Device"), x.requestHeaders.getFirst("X-Sig"), x.requestBody.readBytes()) {
                SetupCopy.read(SetupParts.build(values)).let { bundle ->
                    SetupCopy.Bundle(bundle.parts + ("keys" to (bundle.parts.getValue("keys") + ("desktop_setup_done" to true))))
                }
            }
            reply.sig?.let { x.responseHeaders.add("X-Sig", it) }
            x.sendResponseHeaders(reply.status, reply.body.size.toLong())
            x.responseBody.use { it.write(reply.body) }
        }
        server.start()
        try {
            val transfer = SetupTransfer("127.0.0.1:${server.address.port}", "pc")
            val wait = transfer.poll { _, _, _, _ -> error("too early") }
            assertEquals(PeerSync.PairState.Waiting(code), wait)
            var adopted = false
            val result = transfer.poll { _, key, name, _ -> adopted = name == "main" && key == secret }
            assertEquals(PeerSync.PairState.Paired("main"), result)
            assertTrue(adopted)
            values.forEach { (k, v) -> assertEquals(v, settings.prefs.all[k], k) }
            assertFalse(settings.prefs.contains("desktop_setup_done"))
        } finally {
            server.stop(0)
        }
    }
}
