package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.lang.SeriesCharacterIds
import kumahub.chardict.AniListCharacters
import kumahub.chardict.AniListResponse
import kumahub.chardict.AniListTransport
import kumahub.chardict.CharacterDictionaryBuilder
import org.json.JSONArray
import org.json.JSONObject
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PcCharactersTest {
    private val page = """{"data":{"Media":{"id":20954,"title":{"romaji":"Shokugeki no Soma","english":"Food Wars!","native":"食戟のソーマ"},
        "characters":{"pageInfo":{"hasNextPage":false,"currentPage":1},"edges":[
        {"role":"MAIN","voiceActors":[],"node":{"id":1,"name":{"full":"Souma Yukihira","native":"幸平創真","alternative":[],"alternativeSpoiler":[],"first":"Souma","last":"Yukihira"},
        "image":{"large":"https://img.test/c1.png"},"description":"A cook.","gender":"Male","age":"16","dateOfBirth":{"month":9,"day":1},"bloodType":"A"}}]}}}}"""

    private val api = AniListTransport { body ->
        val q = JSONObject(body).getString("query")
        AniListResponse(200, null, if ("characters(" in q) page else """{"data":{"Media":{"relations":{"edges":[]}}}}""")
    }

    private fun png(w: Int, h: Int) = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB), "png", it) }.toByteArray()

    private val work = Mine(20954, "1", "食戟のソーマ", "Shokugeki no Soma", "", "", "TV", null, "CURRENT", 0, 0.0, 0, emptyList(), 0)

    @Test
    fun buildsTheSeriesDictionaryUnderItsOwnTitle() {
        val builder = CharacterDictionaryBuilder({ png(300, 400) }, PcCharacters.resizer, AniListCharacters(api, { }, { 0 }), sleep = { })
        val (bytes, r) = SeriesCharacterIds.build(builder, 20954, work)
        assertEquals(1, r.characters)
        val file = File.createTempFile("series", ".zip").apply { writeBytes(bytes); deleteOnExit() }
        ZipFile(file).use { z ->
            val title = JSONObject(String(z.getInputStream(z.getEntry("index.json")).readBytes())).getString("title")
            assertEquals(SeriesCharacterIds.title(20954, "食戟のソーマ"), title)
            assertEquals(20954, SeriesCharacterIds.idOf(title))
            val terms = JSONArray(String(z.getInputStream(z.getEntry("term_bank_1.json")).readBytes()))
            assertTrue((0 until terms.length()).any { terms.getJSONArray(it).getString(0) == "幸平創真" })
            val face = ImageIO.read(z.getInputStream(z.entries().asSequence().first { it.name.startsWith("img/c1") }))
            assertEquals(150 to 200, face.width to face.height)
        }
    }

    @Test
    fun theResizerKeepsASmallPictureAndShrinksABigOne() {
        val big = ImageIO.read(ByteArrayInputStream(PcCharacters.resizer.resize(png(800, 600)).bytes))
        assertEquals(160 to 120, big.width to big.height)
        assertEquals("jpg", PcCharacters.resizer.resize(png(50, 50)).ext)
        assertEquals(0, PcCharacters.resizer.resize(byteArrayOf(1, 2, 3)).width)
    }
}
