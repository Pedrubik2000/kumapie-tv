package io.github.pedrubik2000.kumapie.desktop

import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RdAccountTest {
    private val posts = mutableListOf<String>()
    private var polls = 0
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/oauth/v2/device/code") { ex ->
            reply(ex, 200, """{"device_code":"DEV","user_code":"ABC123","interval":1,"expires_in":600,"verification_url":"https://real-debrid.com/device","direct_verification_url":"https://real-debrid.com/device?code=ABC123"}""")
        }
        createContext("/oauth/v2/device/credentials") { ex ->
            if (++polls < 3) reply(ex, 403, """{"error":"authorization_pending"}""") else reply(ex, 200, """{"client_id":"CID","client_secret":"SEC"}""")
        }
        createContext("/oauth/v2/token") { ex ->
            val form = ex.requestBody.readBytes().decodeToString().also { posts += it }
            reply(ex, 200, """{"access_token":"ACC${posts.size}","expires_in":3600,"token_type":"Bearer","refresh_token":"REF${posts.size}"}""")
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
        assertEquals(false, RdAccount.renewIfDue(settings, auth) { 0L })
        assertEquals(true, RdAccount.renewIfDue(settings, auth) { 999_999L })
        assertEquals("ACC1", settings.rdToken)
        assertTrue(settings.addons.any { "realdebrid=ACC1" in it } && settings.addons.none { "realdebrid=OLD" in it })
        assertTrue("code=REF0" in posts[0] && "client_id=CID" in posts[0])
        RdAccount.logOut(settings)
        assertEquals("", settings.rdToken)
        assertTrue(settings.addons.none { "realdebrid=" in it })
        assertTrue(Addons.TORRENTIO_PLAIN in settings.addons)
        assertEquals(false, RdAccount.renewable(settings))
        server.stop(0)
    }

    @Test fun aniListCodeIsTakenWhole() {
        assertEquals("abc.def-123", aniListToken("  abc.def-123\n"))
        assertEquals("tok", aniListToken("https://anilist.co/api/v2/oauth/pin#access_token=tok&token_type=Bearer"))
        assertNull(aniListToken("")); assertNull(aniListToken("two words"))
    }
}
