package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Logos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogoTitleTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun darkGreyLogoWithWhiteOutlineGetsTinted() {
        val letters = 0xFF373737.toInt()
        val outline = 0xFFFFFFFF.toInt()
        val px = IntArray(100) { if (it < 85) letters else outline }
        assertTrue(isDarkMono(px))
        val mask = asMask(px)
        assertEquals(0xFF, mask[0] ushr 24)
        assertEquals(0, mask[99] ushr 24)
    }

    @Test
    fun colourfulLogoKeepsItsColours() {
        val red = 0xFFD02020.toInt()
        val white = 0xFFFFFFFF.toInt()
        assertFalse(isDarkMono(IntArray(100) { if (it < 50) red else white }))
    }

    @Test
    fun logoIsAskedOnceAndNoLogoIsRemembered() = runBlocking {
        var asked = 0
        assertEquals("https://x/logo.png", Logos.get(context, "kitsu:1") { asked++; "https://x/logo.png" })
        assertEquals("https://x/logo.png", Logos.get(context, "kitsu:1") { asked++; "other" })
        assertNull(Logos.get(context, "kitsu:2") { asked++; "" })
        assertNull(Logos.get(context, "kitsu:2") { asked++; "late" })
        assertNull(Logos.get(context, "kitsu:3") { asked++; error("offline") })
        assertNull(Logos.saved(context, "kitsu:3"))
        assertEquals(3, asked)
    }

    @Test
    fun tmdbLogoPrefersJapaneseThenEnglishThenNothing() {
        fun logos(vararg l: Triple<String, String, Double>) = org.json.JSONObject().put("logos", org.json.JSONArray(l.map { (lang, path, votes) ->
            org.json.JSONObject().put("iso_639_1", lang).put("file_path", path).put("vote_average", votes) })).toString()
        val tmdb = "https://image.tmdb.org/t/p/original"
        assertEquals("$tmdb/ja2.png", Logos.pickLogo(logos(Triple("en", "/en.png", 9.0), Triple("ja", "/ja1.png", 1.0), Triple("ja", "/ja2.png", 5.0))))
        assertEquals("$tmdb/en.png", Logos.pickLogo(logos(Triple("ko", "/ko.png", 9.0), Triple("en", "/en.png", 0.0))))
        assertEquals("", Logos.pickLogo(logos(Triple("ko", "/ko.png", 9.0))))
        assertEquals("", Logos.pickLogo("{}"))
    }
}
