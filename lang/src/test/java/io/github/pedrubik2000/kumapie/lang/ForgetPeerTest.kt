package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class ForgetPeerTest {
    @Test fun aForgottenPhoneDoesNotComeBackFromTheOldPeerList() {
        val prefs = SetupBundleTest.Prefs(mapOf(DeviceSync.PEERS to JSONObject().put("Pixel 8a", "s1").put("Tab S7+", "s2").toString()))
        val file = Files.createTempDirectory("forget").resolve("store.json").toFile()
        val store = HubStore(file, "PC", app = SyncProtocol.KUMAPIE)
        KumapieHub.migrate(prefs.getString(DeviceSync.PEERS, null), store)
        store.removePeer("Pixel 8a")
        DeviceSync.forgetPeer(prefs, "Pixel 8a")
        val again = HubStore(file, "PC", app = SyncProtocol.KUMAPIE)
        assertEquals(0, KumapieHub.migrate(prefs.getString(DeviceSync.PEERS, null), again))
        assertNull(again.secretOf("Pixel 8a"))
        assertEquals("s2", again.secretOf("Tab S7+"))
    }
}
