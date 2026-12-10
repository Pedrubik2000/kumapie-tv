package io.github.pedrubik2000.kumapie.mobile

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.ui.TabletRail
import io.github.pedrubik2000.kumapie.mobile.ui.MoreSheet
import io.github.pedrubik2000.kumapie.mobile.ui.destinations
import io.github.pedrubik2000.kumapie.mobile.ui.refreshWordColours
import io.github.pedrubik2000.kumapie.mobile.ui.wide
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.mobile.ui.HomeScreen
import io.github.pedrubik2000.kumapie.mobile.ui.MobileTheme
import io.github.pedrubik2000.kumapie.mobile.ui.PlayerScreen
import io.github.pedrubik2000.kumapie.mobile.ui.PrepareScreen
import io.github.pedrubik2000.kumapie.mobile.ui.DiscoverScreen
import io.github.pedrubik2000.kumapie.mobile.ui.LibraryScreen
import io.github.pedrubik2000.kumapie.mobile.ui.WatchScreen
import io.github.pedrubik2000.kumapie.mobile.ui.SettingsScreen
import io.github.pedrubik2000.kumapie.mobile.ui.ShowScreen
import io.github.pedrubik2000.kumapie.mobile.ui.StatsScreen
import io.github.pedrubik2000.kumapie.mobile.ui.UpdateDialog
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class ShowEpisodes(val showId: String) : Screen
    data class Player(val show: Show, val episode: Episode, val startAt: Double? = null) : Screen
    data class Discover(val open: io.github.pedrubik2000.kumapie.data.Found? = null) : Screen { var keep: io.github.pedrubik2000.kumapie.mobile.ui.DiscoverKeep? = null }
    data class Watch(val query: Map<String, String>) : Screen
    data class Settings(val section: String? = null) : Screen
    data object Stats : Screen
    data object Library : Screen
    data object Review : Screen
    data class Prepare(val query: Map<String, String>) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        io.github.pedrubik2000.kumapie.torrent.TorrentEngine.sweep(this)
        io.github.pedrubik2000.kumapie.lang.CrashCollector.install(this)
        io.github.pedrubik2000.kumapie.data.Startup.updates(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_NAME, "kumapie-v")
        val settings = Settings(this)
        io.github.pedrubik2000.kumapie.lang.OldStores.purge(filesDir, settings.owner).takeIf { it.isNotEmpty() }?.let { android.util.Log.i("kumapie", "old stores deleted: ${it.joinToString()}") }
        io.github.pedrubik2000.kumapie.data.AniListSync(settings.prefs).retry()
        if (settings.server.isBlank()) io.github.pedrubik2000.kumapie.lang.JapaneseModel(applicationContext).warm()
        io.github.pedrubik2000.kumapie.lang.SeriesCharacters.pruneSoon(applicationContext)
        io.github.pedrubik2000.kumapie.data.Jimaku.cache = cacheDir
        val voices = io.github.pedrubik2000.kumapie.mobile.local.NeuralVoices(applicationContext)
        io.github.pedrubik2000.kumapie.lang.Voice.neural = { l, t, r, f -> voices.say(l, t, f, r) }
        intent?.getStringExtra("server")?.let { settings.server = it }
        if (savedInstanceState == null) addonsAndKey(intent, settings)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val library = Library(applicationContext, settings)
        window.decorView.postDelayed({ io.github.pedrubik2000.kumapie.lang.DeviceSync.start(applicationContext) }, 5000)
        val prepare = intent?.takeIf { it.action == android.content.Intent.ACTION_VIEW }?.data?.takeIf { it.host == "prepare" }
            ?.let { u -> u.queryParameterNames.associateWith { u.getQueryParameter(it).orEmpty() } }
        intent?.getStringExtra("say_to_file")?.let { spec ->
            val parts = spec.split("|")
            val l = library.languages.of(parts[0])
            val dir = java.io.File(getExternalFilesDir(null), "tts").apply { mkdirs() }
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                parts.drop(1).forEachIndexed { i, t -> android.util.Log.i("kumapie", "say_to_file $i: ${l.voice.toFile(t, java.io.File(dir, "$i.wav"))}") }
            }
        }
        setContent { MobileTheme { App(library, prepare = prepare); io.github.pedrubik2000.kumapie.mobile.ui.CardPeek() } }
        HachidoriMode.refresh(this)
    }

    override fun onResume() {
        super.onResume()
        HachidoriMode.attach(this)
    }

    override fun onPause() {
        if (HachidoriMode.on(this)) HachidoriMode.of(this).flush()
        super.onPause()
    }

    override fun onDestroy() {
        io.github.pedrubik2000.hachidori.Hachidori.get(this).detach(this)
        super.onDestroy()
    }

    private fun aniListLogin(intent: android.content.Intent): Boolean {
        val data = intent.data?.takeIf { it.host == "anilist-auth" } ?: return false
        val token = io.github.pedrubik2000.kumapie.data.AniList.tokenOf(data.toString()) ?: return true
        val settings = Settings(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            val said = runCatching { settings.logInAniList(token) }.fold({ tr("✓ AniList: %s", it) }, { it.message ?: it.toString() })
            android.widget.Toast.makeText(applicationContext, said, android.widget.Toast.LENGTH_LONG).show()
            io.github.pedrubik2000.kumapie.mobile.ui.aniListLogins.intValue++
        }
        return true
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (aniListLogin(intent)) return
        if (intent.data?.host == "prepare") {
            setIntent(intent)
            recreate()
            return
        }
        intent.getStringExtra("server")?.let {
            Settings(this).server = it
            recreate()
        }
        if (addonsAndKey(intent, Settings(this))) recreate()
    }

    private fun addonsAndKey(intent: android.content.Intent?, settings: Settings): Boolean {
        var any = false
        intent?.getStringExtra("addon")?.let { a -> settings.addons = if (a.isBlank()) emptyList() else (settings.addons + a.trim()).distinct(); any = true }
        intent?.getStringExtra("jimaku")?.let { settings.jimakuKey = it; any = true }
        return any
    }
}

@Composable
fun App(library: Library, prepare: Map<String, String>? = null) {
    val settings = library.settings
    var server by remember { mutableStateOf(settings.server) }
    var onboarded by remember { mutableStateOf(io.github.pedrubik2000.kumapie.data.Startup.onboarded(settings.prefs.all)) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home).apply { if (prepare != null) add(Screen.Prepare(prepare)) } }
    val context = androidx.compose.ui.platform.LocalContext.current
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    var shows by remember { mutableStateOf<List<Show>>(emptyList()) }
    var homeLang by remember { mutableStateOf("ja") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var looking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (stack.last() != Screen.Home) runCatching { library.shows().first }.onSuccess { shows = it }
    }
    LaunchedEffect(Unit) {
        update = io.github.pedrubik2000.kumapie.data.Startup.update(BuildConfig.DEBUG)
    }
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val gate = io.github.pedrubik2000.kumapie.data.Startup.gate(server, onboarded)
    LaunchedEffect(gate, server) {
        if (gate != io.github.pedrubik2000.kumapie.data.Gate.APP || server.isNotEmpty()) return@LaunchedEffect
        val dicts = io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.get(appContext)
        if (io.github.pedrubik2000.kumapie.lang.dictionaryEngineError() == null && dicts.lacksRecommended(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE))
            runCatching { dicts.installRecommended(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) {} }
                .onSuccess { it.forEach { l -> android.util.Log.i("kumapie", "ja dictionary: $l") } }
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ReadingCharacters.sync(appContext, library.settings) }
    }
    LaunchedEffect(Unit) {
        library.refreshWordColours()
        library.syncProgress()
    }
    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }

    fun top(s: Screen?) { while (stack.size > 1) stack.removeAt(stack.lastIndex); if (s != null) stack += s }
    var more by remember { mutableStateOf(false) }
    val (main, extra) = destinations(homeLang, { top(Screen.Discover()) }, { top(Screen.Library) },
        { top(Screen.Stats) }, if (server.isEmpty()) ({ top(Screen.Review) }) else null, refresh = stack.last()) { top(Screen.Settings(null)) }
    val tab: String? = when (stack.last()) {
        is Screen.Discover -> tr("Discover")
        Screen.Library -> tr("Library")
        Screen.Review -> tr("Review")
        Screen.Stats, is Screen.Settings -> null
        is Screen.ShowEpisodes -> ""
        else -> "-"
    }

    Row(Modifier.fillMaxSize().background(io.github.pedrubik2000.kumapie.ui.Colors.background)) {
    io.github.pedrubik2000.kumapie.mobile.ui.AllowPrompt(hold = stack.last().let { it is Screen.Player || it is Screen.Watch}, onSettings = { stack += Screen.Settings("device") })
    io.github.pedrubik2000.kumapie.mobile.ui.CrashPrompt(show = gate == io.github.pedrubik2000.kumapie.data.Gate.APP && stack.last() == Screen.Home)
    if (wide() && tab != "-") Box(Modifier.fillMaxHeight().width(80.dp), contentAlignment = Alignment.CenterStart) {
        TabletRail(main, tab, { top(null) }, { more = true })
    }
    Box(Modifier.weight(1f).fillMaxHeight()) {
        if (gate == io.github.pedrubik2000.kumapie.data.Gate.ONBOARDING) {
            io.github.pedrubik2000.kumapie.mobile.ui.OnboardingScreen(library, onDone = { server = settings.server; onboarded = true })
        } else when (val screen = stack.last()) {
            Screen.Home -> HomeScreen(
                library,
                onShows = { shows = it },
                onShow = { s ->
                    if (s.kind != "stream") stack += Screen.ShowEpisodes(s.id)
                    else s.episodes.firstOrNull()?.let { e -> stack += Screen.Discover(io.github.pedrubik2000.kumapie.data.streamFound(s, e)) }
                },
                onPlay = { s, e ->
                    when (val r = io.github.pedrubik2000.kumapie.data.route(s, e, server.isNotEmpty())) {
                        io.github.pedrubik2000.kumapie.data.Route.Player -> stack += Screen.Player(s, e)
                        is io.github.pedrubik2000.kumapie.data.Route.Watch -> stack += Screen.Watch(r.query)
                        is io.github.pedrubik2000.kumapie.data.Route.Discover -> settings.prefs.fileUsed(e.id)?.let { stack += Screen.Watch(it) } ?: run {
                            if (looking) return@run
                            looking = true
                            android.widget.Toast.makeText(context, tr("Looking for a file…"), android.widget.Toast.LENGTH_SHORT).show()
                            scope.launch {
                                val q = runCatching { io.github.pedrubik2000.kumapie.data.TitlePage(library.discovery, r.found).best(e.id, io.github.pedrubik2000.kumapie.data.streamQuery(s, e).getValue("title")) }.getOrNull()
                                looking = false
                                stack += q?.let { Screen.Watch(it) } ?: Screen.Discover(r.found)
                            }
                        }
                    }
                },
                onStats = { stack += Screen.Stats },
                onDiscover = { stack += Screen.Discover() },
                onLibrary = { stack += Screen.Library },
                onDiscovered = { stack += Screen.Discover(it) },
                onReview = if (server.isEmpty()) ({ stack += Screen.Review }) else null,
                homeLang = homeLang,
                onHomeLang = { homeLang = it; settings.prefs.edit().putString("home_lang", it).apply() },
                onSettings = { stack += Screen.Settings(it) },
            )
            is Screen.ShowEpisodes -> shows.firstOrNull { it.id == screen.showId }?.let { show ->
                ShowScreen(library, show, onPlay = { stack += Screen.Player(show, it) }, onBack = { stack.removeAt(stack.lastIndex) })
            }
            is Screen.Player -> PlayerScreen(library, screen.show, screen.episode, screen.startAt, onBack = { stack.removeAt(stack.lastIndex) })
            is Screen.Discover -> DiscoverScreen(library, onWatch = { stack += Screen.Watch(it) }, onBack = { stack.removeAt(stack.lastIndex) }, onTitle = { stack += Screen.Discover(it) }, start = screen.open,
                keep = screen.keep ?: io.github.pedrubik2000.kumapie.mobile.ui.DiscoverKeep(library.settings, screen.open).also { screen.keep = it })
            is Screen.Watch -> androidx.compose.runtime.key(screen.query) {
                WatchScreen(library, screen.query, onNext = { stack[stack.lastIndex] = Screen.Watch(it) }, onBack = { stack.removeAt(stack.lastIndex) }, onOpen = { stack[stack.lastIndex] = Screen.Discover(it) },
                    onSeries = { f -> if (stack.getOrNull(stack.lastIndex - 1) is Screen.Discover) stack.removeAt(stack.lastIndex) else stack[stack.lastIndex] = Screen.Discover(f) })
            }
            is Screen.Prepare -> PrepareScreen(library, screen.query, onPlay = { s, e -> stack[stack.lastIndex] = Screen.Player(s, e) }, onBack = { stack.removeAt(stack.lastIndex) })
            is Screen.Settings -> SettingsScreen(library, onSaved = { server = settings.server },
                onUpdate = { update = it }, section = screen.section)
            Screen.Stats -> StatsScreen(library)
            Screen.Library -> LibraryScreen(library, onOpen = { stack += Screen.Discover(it) }, onLogin = { stack += Screen.Settings("anilist") }, onBack = { stack.removeAt(stack.lastIndex) })
            Screen.Review -> io.github.pedrubik2000.kumapie.mobile.ui.ReviewScreen(remember(homeLang) { io.github.pedrubik2000.kumapie.lang.ownReview(context, homeLang) })
        }
        if (gate == io.github.pedrubik2000.kumapie.data.Gate.APP && stack.last().let { it == Screen.Home || it is Screen.Discover })
            io.github.pedrubik2000.kumapie.mobile.ui.RdMissingLine(settings, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)) { stack += Screen.Settings(null) }
        update?.let { UpdateDialog(it, onClose = { update = null }) }
    }
    }
    if (more) MoreSheet(extra) { more = false }
}
