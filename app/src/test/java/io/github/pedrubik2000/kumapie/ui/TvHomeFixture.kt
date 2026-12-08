package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.sun.net.httpserver.HttpServer
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.JitenApi
import io.github.pedrubik2000.kumapie.lang.JitenHttp
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import io.github.pedrubik2000.kumapie.lang.JitenStore
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.net.InetSocketAddress

@OptIn(ExperimentalTestApi::class)
abstract class TvHomeFixture {
    @get:Rule val rule = createComposeRule()

    lateinit var server: HttpServer

    @Before fun startServer() {
        takeRailLast()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x ->
            val body = if (x.requestURI.path == "/api/tv/shows") showsBody.toByteArray() else ByteArray(0)
            x.sendResponseHeaders(if (body.isEmpty()) 404 else 200, if (body.isEmpty()) -1 else body.size.toLong())
            x.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After fun stopServer() = server.stop(0)

    var showsBody = SHOWS

    var discoverCalls = 0

    var home by mutableStateOf(true)

    var screen by mutableStateOf("home")

    var tick by mutableStateOf(0)

    fun openHome(queue: JitenQueue? = null, settle: Boolean = true) {
        rule.setContent {
            val settings = Settings(LocalContext.current)
            if (screen == "library") LibraryScreen(Api("http://127.0.0.1:${server.address.port}"), settings, onHome = { screen = "home" }, onDiscover = {}, onReview = {}, onSettings = {}, onOpen = {})
            else if (home) HomeScreen(Api("http://127.0.0.1:${server.address.port}"), settings, "p",
                onShow = {}, onPlay = { _, _ -> }, onSettings = {}, onStats = { home = false },
                onLibrary = { screen = "library" }, onDiscover = { discoverCalls++ }, jiten = queue, lists = { null })
        }
        if (settle) rule.waitUntil(5_000) { focused() == RESUME }
    }

    fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.Text)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            ?: c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    }

    fun press(vararg keys: Long) = keys.map(::Key).forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    fun logIn(vararg mine: JSONObject) {
        val settings = Settings(RuntimeEnvironment.getApplication())
        settings.prefs.edit().putString("anilist_token", "t").putString("anilist_user", "pedro")
            .putString(AniListLists.CACHE + "_pedro", JSONArray(mine.toList()).toString()).commit()
        val covers = RuntimeEnvironment.getApplication().getSharedPreferences("backdrops_kitsu", 0).edit()
        mine.forEach { covers.putString("kitsu:" + it.getString("kitsu"), "/b/${it.getString("kitsu")}.jpg") }
        covers.commit()
    }

    fun queueWith(vararg values: Pair<String, TitleDifficulty>): JitenQueue {
        val store = JitenStore(File(RuntimeEnvironment.getApplication().cacheDir, "jiten-test-${System.nanoTime()}.json"))
        values.forEachIndexed { i, (kitsu, d) -> store.linkKitsu(kitsu, 100 + i); store.put(100 + i, d) }
        return JitenQueue(store, JitenApi(JitenHttp), resolve = { null }, idle = { false })
    }

    fun waitForCard(title: String) = rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty() }

    val memory = HomeMemory()

    fun openReturning() {
        rule.setContent {
            val settings = Settings(LocalContext.current)
            val t = tick
            if (home) HomeScreen(Api("http://127.0.0.1:${server.address.port}"), settings, "p", onShow = { opened = "show:" + it.id }, onPlay = { _, _ -> home = false },
                onSettings = {}, onStats = {}, onLibrary = {}, onDiscover = {}, onDiscovered = { home = false },
                lists = { if (t < 0) emptyList() else null }, memory = memory)
        }
        rule.waitUntil(5_000) { focused() == RESUME }
    }

    fun openAndComeBack(vararg to: Long, card: String, meanwhile: () -> Unit = {}) {
        press(*to)
        assertEquals(card, focused())
        press(OK)
        assertEquals(false, home)
        meanwhile()
        home = true
        rule.waitUntil(5_000) { focused() == card }
    }

    var body by mutableStateOf<HomeData?>(null)

    fun focusedIsRemove() = focused()?.contains("Remove from Continue watching") == true

    var opened: String? = null

    companion object {
        const val RESUME = "▶  RESUME"
        val RAIL_LABELS = setOf("Home", "Library", "Review", "Stats", "Pedro", "Settings")
        val DOWN = Key.DirectionDown.keyCode; val UP = Key.DirectionUp.keyCode; val RIGHT = Key.DirectionRight.keyCode
        val BACK = Key.Back.keyCode; val OK = Key.DirectionCenter.keyCode

        fun mine(id: String, name: String, status: String, progress: Int, episodes: Int, average: Int = 0, next: Int = 0, nextAt: Long = 0) = JSONObject()
            .put("id", id.toInt()).put("kitsu", id).put("native", name).put("romaji", name).put("cover", "/c/$id.jpg").put("banner", "")
            .put("format", "TV").put("episodes", episodes).put("status", status).put("progress", progress).put("score", 0.0)
            .put("average", average).put("genres", JSONArray(listOf("Adventure"))).put("year", 2023).put("next", next).put("nextAt", nextAt)

        fun episode(id: String, resume: Double?, at: Long) =
            """{"id":"$id","title":"Episode 1","season":1,"episode":1,"duration":1400,"thumb":"/t/$id.jpg","scenes":10,
               "seen":2,"easy":80,"resume":${resume ?: "null"},"resumed_at":$at,"watched":false}"""

        fun show(id: String, title: String, kind: String, vararg episodes: String) =
            """{"id":"$id","title":"$title","kind":"$kind","poster":"/p/$id.jpg","lang":"ja","episodes":[${episodes.joinToString(",")}]}"""

        val SHOWS = """{"shows":[${listOf(
            show("a", "Alpha", "anime", episode("a1", 300.0, 200)),
            show("b", "Beta", "anime", episode("b1", 500.0, 100)),
            show("c", "Gamma", "shows", episode("c1", null, 0)),
        ).joinToString(",")}]}"""
    }
}
