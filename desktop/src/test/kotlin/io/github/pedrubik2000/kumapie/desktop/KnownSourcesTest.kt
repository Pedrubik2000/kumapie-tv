package io.github.pedrubik2000.kumapie.desktop

import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.lang.Jiten
import io.github.pedrubik2000.kumapie.lang.Reply as JitenReply
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KnownSourcesTest {
    @Test
    fun parsesJitenCsvAndPlainLines() {
        val csv = sequenceOf("﻿word,rank", "猫,1", "\"犬\",2", "", "# note", "食べる,3")
        assertEquals(setOf("猫", "犬", "食べる"), KnownSources.parse(csv))
        assertEquals(setOf("猫", "犬"), KnownSources.parse(sequenceOf("猫", " 犬 ", "猫")))
        assertEquals(setOf("猫"), KnownSources.parse(sequenceOf("猫\t12", "word\trank")))
    }

    @Test
    fun ankiWordsTakeSpellingFromTheWordField() {
        val notes = JSONArray().put(info("食べる", "たべる")).put(info("<b>犬</b>[いぬ]", "")).put(JSONObject().put("fields", JSONObject()))
        assertEquals(setOf("食べる", "犬"), KnownSources.ankiWords(notes, "Word", "Reading"))
    }

    @Test
    fun readsADeckFromAnkiConnectOnLoopback() {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        val seen = ArrayList<String>()
        server.createContext("/") { ex ->
            val req = JSONObject(ex.requestBody.bufferedReader().readText())
            seen += req.getString("action")
            val result = when (req.getString("action")) {
                "modelNames" -> JSONArray().put("Basic").put("Japanese")
                "modelFieldNames" -> if (req.getJSONObject("params").getString("modelName") == "Japanese") {
                    JSONArray().put("Expression").put("Kana")
                } else JSONArray().put("Front").put("Back")
                "findNotes" -> JSONArray().put(1)
                else -> JSONArray().put(JSONObject().put("fields", JSONObject()
                    .put("Expression", JSONObject().put("value", "猫")).put("Kana", JSONObject().put("value", "ねこ"))))
            }
            val out = JSONObject().put("result", result).put("error", JSONObject.NULL).toString().toByteArray()
            ex.sendResponseHeaders(200, out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val fields = KnownSources.ankiFields(url)
            assertEquals(mapOf("Basic" to listOf("Front", "Back"), "Japanese" to listOf("Expression", "Kana")), fields)
            val (word, reading) = fields.getValue("Japanese")
            val ids = KnownSources.call("findNotes", JSONObject(), url) as JSONArray
            val notes = KnownSources.call("notesInfo", JSONObject().put("notes", ids), url) as JSONArray
            assertEquals(setOf("猫"), KnownSources.ankiWords(notes, word, reading))
            assertEquals(listOf("modelNames", "modelFieldNames", "modelFieldNames", "findNotes", "notesInfo"), seen)
        } finally { server.stop(0) }
    }

    @Test
    fun saysPlainlyWhenAnkiIsNotRunning() {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val e = assertFailsWith<IllegalStateException> { KnownSources.call("findNotes", JSONObject(), "http://127.0.0.1:$port") }
        assertTrue(e.message!!.startsWith("Anki isn't running"))
    }

    private fun info(word: String, reading: String) = JSONObject().put("fields", JSONObject()
        .put("Word", JSONObject().put("value", word)).put("Reading", JSONObject().put("value", reading)))

    @Test
    fun jitenChoiceRoundTripsTheTabletFormat() {
        assertEquals(5000 to setOf("particles", "grammar"), Jiten.choice(Jiten.encode(5000, setOf("particles", "grammar"))))
        assertEquals(1000 to emptySet(), Jiten.choice("1000|"))
        assertEquals(null, Jiten.choice(null))
        assertEquals(null, Jiten.choice("junk"))
    }

    @Test
    fun jitenFixtureGivesTheTopWordsAndCategories() {
        val csv = "word,reading,rank\n猫,ねこ,1\n犬,いぬ,2\n鳥,とり,3\n"
        val top = Jiten.top(2) { _, _ -> JitenReply(200, csv.byteInputStream(), null) }
        assertEquals(setOf("猫", "犬"), top)
        assertEquals(setOf("は", "が"), Jiten.lists(sequenceOf("# x", "particles\tは", "particles\tが", "counters\t個"), setOf("particles")))
    }

    @Test
    fun followsTheSyncedChoiceAndDropsItWhenCleared() {
        val settings = io.github.pedrubik2000.kumapie.data.Settings(android.content.Context())
        val asked = ArrayList<Pair<Int, Set<String>>>()
        val fetch = { n: Int, s: Set<String> -> asked += n to s; setOf("猫") }
        KnownSources.chooseJiten(settings, 2000 to setOf("grammar"))
        KnownSources.followJiten(settings, fetch)
        KnownSources.followJiten(settings, fetch)
        assertEquals(listOf(2000 to setOf("grammar")), asked)
        assertTrue(KnownSources.has("猫"))
        KnownSources.chooseJiten(settings, null)
        KnownSources.followJiten(settings, fetch)
        assertTrue(!KnownSources.has("猫"))
        KnownSources.chooseJiten(settings, 1000 to emptySet())
        KnownSources.followJiten(settings) { _, _ -> error("jiten.moe: HTTP 503") }
        assertEquals("jiten.moe: HTTP 503", KnownSources.jitenProblem)
        KnownSources.chooseJiten(settings, null)
        KnownSources.followJiten(settings, fetch)
    }
}
