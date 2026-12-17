package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.hub.HubStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class PcAnkiThroughHubTest {
    private val hub = HubStore(Files.createTempDirectory("hub").resolve("hub.json").toFile(), "hub")

    private fun file(device: String) = JSONObject().put("format", "kumapie-device-1").put("device", device).put("person", "me")

    private fun pc(made: Long, anki: List<String>) = file("PC").put("carded",
        JSONObject().put("PC", JSONObject().put("made", made).put("keys", JSONArray()).put("anki", JSONArray(anki))))

    @Test fun thePcsAnkiListReachesTheTvWholeAndAnEmptyOneClearsIt() {
        hub.merge(pc(5, listOf("猫", "犬")))
        assertEquals(setOf("猫", "犬"), WordSync.anki(hub.merge(file("TV")).optJSONObject("carded")))
        hub.merge(pc(6, emptyList()))
        assertEquals(emptySet<String>(), WordSync.anki(hub.merge(file("TV")).optJSONObject("carded")))
    }
}
