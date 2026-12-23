package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.lang.StreamsMerge
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubStore
import org.json.JSONObject

class ContinueSyncTest {
    @Test fun leavingAnEpisodeSendsCompletionBeforeTheTabletReconnects() {
        val root = Context.dataDir.resolve("prefs").apply { mkdirs() }
        val dir = Files.createTempDirectory(root.toPath(), "continue-").toFile()
        try {
            val hub = HubStore(dir.resolve("store.json"), "test", app = SyncProtocol.KUMAPIE)
            val pc = SharedPreferences.open("${dir.name}/pc")
            val tablet = SharedPreferences.open("${dir.name}/tablet")
            val id = "kitsu:50021"
            val ep = "$id:9"
            fun send(device: String, prefs: SharedPreferences): JSONObject {
                val file = JSONObject().put("format", "kumapie-device-1").put("device", device).put("person", "me")
                return hub.merge(file.put("streams", StreamsMerge.json(StreamsMerge.mine(prefs)))).getJSONObject("streams")
            }
            tablet.edit().putString("alone_saved", """[{"id":"$id","name":"Test","type":"series"}]""")
                .putString("alone_last_$id", """{"id":"$ep","at":100}""")
                .putFloat("alone_pos_$ep", 416f).putFloat("alone_len_$ep", 1440f).apply()
            StreamsMerge.write(pc, StreamsMerge.streams(StreamsMerge.mine(pc), send("tablet", tablet)))
            val backend = StreamBackend(Addons(emptyList(), pc), pc, mapOf("id" to ep))
            backend.leave(1420.0, 1440000) { send("pc", pc) }
            val android = Addons(emptyList(), tablet)
            assertEquals(ep, android.goingNow().single().second.id)
            val received = send("tablet", tablet)
            StreamsMerge.write(tablet, StreamsMerge.streams(StreamsMerge.mine(tablet), received))
            assertEquals("$id:10", android.goingNow().single().second.id)
            assertEquals(null, android.goingNow().single().second.resume)
            val finale = "$id:10"
            val desktop = Addons(emptyList(), pc)
            desktop.lastOfSeries(finale)
            val player = StreamBackend(desktop, pc, mapOf("id" to finale))
            player.reachedEnd(1440000) { send("pc", pc) }
            assertEquals(emptyList(), desktop.goingNow())
            StreamsMerge.write(tablet, StreamsMerge.streams(StreamsMerge.mine(tablet), send("tablet", tablet)))
            assertEquals(emptyList(), android.goingNow())
        } finally {
            dir.deleteRecursively()
        }
    }
}
