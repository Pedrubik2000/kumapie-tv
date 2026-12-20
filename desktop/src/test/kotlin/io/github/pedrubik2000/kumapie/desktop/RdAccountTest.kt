package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.RdAuth
import io.github.pedrubik2000.kumapie.data.RdAccount

import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RdAccountTest {
    private val posts = mutableListOf<String>()
    private var polls = 0
    private var tokenStatus = 200
    private var credentials = 403 to """{"error":"authorization_pending"}"""
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/oauth/v2/device/code") { ex ->
            reply(ex, 200, """{"device_code":"DEV","user_code":"ABC123","interval":1,"expires_in":600,"verification_url":"https://real-debrid.com/device","direct_verification_url":"https://real-debrid.com/device?code=ABC123"}""")
        }
        createContext("/oauth/v2/device/credentials") { ex ->
            if (++polls < 3) reply(ex, credentials.first, credentials.second) else reply(ex, 200, """{"client_id":"CID","client_secret":"SEC"}""")
        }
        createContext("/oauth/v2/token") { ex ->
            val form = ex.requestBody.readBytes().decodeToString().also { posts += it }
            if (tokenStatus != 200) reply(ex, tokenStatus, """{"error":"bad_refresh"}""") else reply(ex, 200, """{"access_token":"ACC${posts.size}","expires_in":3600,"token_type":"Bearer","refresh_token":"REF${posts.size}"}""")
        }
        start()
    }
    private val auth = RdAuth("http://127.0.0.1:${server.address.port}")
    private fun reply(ex: com.sun.net.httpserver.HttpExchange, code: Int, body: String) {
        ex.sendResponseHeaders(code, body.length.toLong()); ex.responseBody.use { it.write(body.toByteArray()) }
    }

    @Test fun deviceFlowPollsUntilApprovedThenTradesTheCode() = runBlocking {
        val d = auth.start()
        assertEquals("ABC123", d.user)
        assertTrue("code=ABC123" in d.url)
        val t = auth.waitFor(d, pause = {})
        assertEquals(3, polls)
        assertEquals("ACC1", t.access); assertEquals("REF1", t.refresh); assertEquals("CID", t.clientId); assertEquals("SEC", t.secret)
        assertTrue("code=DEV" in posts[0] && "client_secret=SEC" in posts[0] && "grant_type=http%3A%2F%2Foauth.net%2Fgrant_type%2Fdevice%2F1.0" in posts[0])
        server.stop(0)
    }

    @Test fun aWaitingAnswerWithANullErrorKeepsPolling() = runBlocking {
        credentials = 403 to """{"error":null,"error_code":null}"""
        assertEquals("ACC1", auth.waitFor(auth.start(), pause = {}).access)
        assertEquals(3, polls)
        server.stop(0)
    }

    @Test fun expiredCodeFails() = runBlocking {
        val d = RdAuth.Device("DEV", "ABC123", "u", 1, 0)
        assertFailsWith<RdAuth.Failed> { auth.waitFor(d, pause = {}) }
        server.stop(0)
    }

    @Test fun tokenIsRenewedOnlyWhenDueAndRdComesFirst() = runBlocking {
        val settings = Settings(android.content.Context())
        RdAccount.logOut(settings)
        settings.addons = listOf(Addons.KITSU)
        settings.streamTorrents(true)
        assertTrue(Addons.TORRENTIO_PLAIN in settings.addons)
        RdAccount.store(settings, RdAuth.Tokens("OLD", "REF0", "CID", "SEC", 1_000_000L))
        assertEquals("OLD", settings.rdToken)
        assertTrue(settings.addons.none { it == Addons.TORRENTIO_PLAIN })
        assertTrue(settings.addons.any { "realdebrid=OLD" in it })
        assertTrue(Addons.KITSU in settings.addons)
        assertEquals(RdAccount.State.OURS, RdAccount.state(settings))
        assertEquals(false, RdAccount.renewIfDue(settings, auth) { 0L })
        assertEquals(true, RdAccount.renewIfDue(settings, auth) { 999_999L })
        assertEquals("ACC1", settings.rdToken)
        assertTrue(settings.addons.any { "realdebrid=ACC1" in it } && settings.addons.none { "realdebrid=OLD" in it })
        assertTrue("code=REF0" in posts[0] && "client_id=CID" in posts[0])
        RdAccount.logOut(settings)
        assertEquals("", settings.rdToken)
        assertTrue(settings.addons.none { "realdebrid=" in it })
        assertTrue(Addons.TORRENTIO_PLAIN in settings.addons)
        assertEquals(RdAccount.State.OUT, RdAccount.state(settings))
        server.stop(0)
    }

    private fun fresh(vararg addons: String): Settings {
        val settings = Settings(android.content.Context())
        RdAccount.logOut(settings)
        settings.addons = addons.toList()
        return settings
    }

    @Test fun customTorrentioUrlKeepsItsOptionsAndOtherAddonsStay() {
        val custom = "https://torrentio.example/sort=seeders|realdebrid=OLD/manifest.json"
        val settings = fresh(Addons.KITSU, custom, "https://other.example/manifest.json")
        RdAccount.store(settings, RdAuth.Tokens("NEW", "R", "C", "S", 5L))
        assertEquals(listOf(Addons.KITSU, "https://torrentio.example/sort=seeders|realdebrid=NEW/manifest.json", "https://other.example/manifest.json"), settings.addons)
        server.stop(0)
    }

    @Test fun noTorrentioUrlGetsTheDefaultOneAndNothingElseMoves() {
        val settings = fresh(Addons.KITSU, "https://other.example/manifest.json")
        RdAccount.store(settings, RdAuth.Tokens("NEW", "R", "C", "S", 5L))
        assertEquals(listOf(Addons.KITSU, "https://other.example/manifest.json", Addons.torrentio("NEW")), settings.addons)
        server.stop(0)
    }

    @Test fun aKeyFromAnotherDeviceIsNeitherRenewedNorReplaced() = runBlocking {
        val settings = fresh()
        RdAccount.store(settings, RdAuth.Tokens("OURS", "R", "C", "S", 1L))
        settings.rdToken = "PERMANENT"
        assertEquals(RdAccount.State.OTHER, RdAccount.state(settings))
        assertEquals(false, RdAccount.renewIfDue(settings, auth) { 9_999_999L })
        assertTrue(posts.isEmpty())
        assertEquals("PERMANENT", settings.rdToken)
        assertEquals(RdAccount.State.OTHER, RdAccount.state(settings))
        settings.rdToken = "OURS"
        assertEquals(false, RdAccount.renewIfDue(settings, auth) { 9_999_999L })
        assertTrue(posts.isEmpty())
        RdAccount.logOut(settings)
        server.stop(0)
    }

    @Test fun aRefusedRefreshEndsTheLoginButANetworkErrorKeepsIt() = runBlocking {
        val settings = fresh(Addons.TORRENTIO_PLAIN)
        RdAccount.store(settings, RdAuth.Tokens("OLD", "R", "C", "S", 1L))
        tokenStatus = 503
        assertFailsWith<RdAuth.Failed> { RdAccount.renewIfDue(settings, auth) { 9_999_999L } }
        assertEquals("OLD", settings.rdToken)
        tokenStatus = 400
        assertEquals(false, RdAccount.renewIfDue(settings, auth) { 9_999_999L })
        assertEquals("", settings.rdToken)
        assertTrue(settings.addons.none { "realdebrid=" in it })
        assertTrue(RdAccount.ended(settings))
        tokenStatus = 429
        RdAccount.store(settings, RdAuth.Tokens("OLD", "R", "C", "S", 1L))
        assertFailsWith<RdAuth.Failed> { RdAccount.renewIfDue(settings, auth) { 9_999_999L } }
        assertEquals("OLD", settings.rdToken)
        server.stop(0)
    }

    @Test fun anyAnswerButPendingEndsTheLogin() = runBlocking {
        credentials = 403 to """{"error":"access_denied"}"""
        val e = assertFailsWith<RdAuth.Failed> { auth.waitFor(RdAuth.Device("DEV", "ABC123", "u", 1, 600), pause = {}) }
        assertTrue("access_denied" in e.message.orEmpty())
        server.stop(0)
    }

    @Test fun logOutKeepsTheOptionsOfACustomTorrentioUrl() {
        val settings = fresh("https://torrentio.strem.fun/sort=seeders|realdebrid=OLD/manifest.json", "https://torrentio.strem.fun/realdebrid=OLD%7Climit=3/manifest.json", Addons.torrentio("OLD"))
        settings.rdToken = "OLD"
        RdAccount.logOut(settings)
        assertEquals(listOf("https://torrentio.strem.fun/sort=seeders/manifest.json", "https://torrentio.strem.fun/limit=3/manifest.json"), settings.addons)
        server.stop(0)
    }

    @Test fun pollingSurvivesServerErrorsAndStopsOnAnExplicitOne() = runBlocking {
        credentials = 503 to """{"error":"busy"}"""
        val t = auth.waitFor(RdAuth.Device("DEV", "ABC123", "u", 1, 600), pause = {})
        assertEquals("ACC1", t.access)
        server.stop(0)
    }
}
