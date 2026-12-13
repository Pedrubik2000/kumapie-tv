package io.github.pedrubik2000.kumapie.lang

import android.content.ContextWrapper
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Settings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainHubTest {
    private fun settings(vararg p: Pair<String, Any?>) = Settings(object : ContextWrapper(null) {
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = SetupBundleTest.Prefs(mapOf(*p))
    })

    @Test fun aClientNamesItsHub() = assertEquals("192.168.0.10:${DeviceSync.PORT}" to "PC",
        DeviceSync.mainHub(settings("sync_with" to JSONObject().put("name", "PC").put("address", "192.168.0.10").put("secret", "s").toString()), "Tab", null))

    @Test fun theHubItselfIsLoopbackOnItsRealPort() = assertEquals("127.0.0.1:51234" to "Tab", DeviceSync.mainHub(settings(DeviceSync.ANSWERS to true), "Tab", 51234))

    @Test fun aHubWhoseServerIsDownHasNoAddress() = assertNull(DeviceSync.mainHub(settings(DeviceSync.ANSWERS to true), "Tab", null))

    @Test fun aLoneDeviceHasNoHub() = assertNull(DeviceSync.mainHub(settings(), "Tab", 47823))
}
