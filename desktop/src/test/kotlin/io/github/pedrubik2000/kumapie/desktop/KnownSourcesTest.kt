package io.github.pedrubik2000.kumapie.desktop

import com.sun.net.httpserver.HttpServer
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
            val result: Any = if (req.getString("action") == "findNotes") JSONArray().put(1) else JSONArray().put(info("猫", "ねこ"))
            val out = JSONObject().put("result", result).put("error", JSONObject.NULL).toString().toByteArray()
            ex.sendResponseHeaders(200, out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val ids = KnownSources.call("findNotes", JSONObject(), url) as JSONArray
            val notes = KnownSources.call("notesInfo", JSONObject().put("notes", ids), url) as JSONArray
            assertEquals(setOf("猫"), KnownSources.ankiWords(notes, "Word", "Reading"))
            assertEquals(listOf("findNotes", "notesInfo"), seen)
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
}
