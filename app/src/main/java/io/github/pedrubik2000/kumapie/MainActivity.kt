package io.github.pedrubik2000.kumapie

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Gate
import io.github.pedrubik2000.kumapie.i18n.Tr
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.ui.ButtonsScreen
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.HomeScreen
import io.github.pedrubik2000.kumapie.ui.KumapieTheme
import io.github.pedrubik2000.kumapie.ui.PlayerScreen
import io.github.pedrubik2000.kumapie.ui.SettingsScreen
import io.github.pedrubik2000.kumapie.ui.ShowScreen
import io.github.pedrubik2000.kumapie.ui.StatsScreen
import io.github.pedrubik2000.kumapie.ui.UpdateDialog
import io.github.pedrubik2000.kumapie.ui.onBackKey
import io.github.pedrubik2000.kumapie.update.Updater
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class ShowEpisodes(val show: Show) : Screen
    data class Player(val show: Show, val episode: Episode) : Screen
    data object Settings : Screen
    data object Buttons : Screen
    data object Stats : Screen
    data class Discover(val open: io.github.pedrubik2000.kumapie.data.Found? = null) : Screen
    data class Review(val lang: String, val then: Pair<Show, Episode>? = null) : Screen
    data object Library : Screen
}

private const val PERSON = "pedro"

var Settings.profile: String
    get() = prefs.getString("profile", "") ?: ""
    set(value) = prefs.edit().putString("profile", value).apply()

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        Restart.homeSaved = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        Restart.homeSaved = true
    }

    override fun onStop() {
        super.onStop()
        if (Restart.owed && !io.github.pedrubik2000.kumapie.data.Playing.on && !isChangingConfigurations) Restart.quietly(Settings(this))
    }

    override fun onStart() {
        super.onStart()
        io.github.pedrubik2000.kumapie.data.AniListSync(Settings(this).prefs).retry()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        io.github.pedrubik2000.kumapie.ui.installPictures()
        io.github.pedrubik2000.kumapie.torrent.TorrentEngine.sweep(this)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val fonts = androidx.compose.ui.text.font.createFontFamilyResolver(applicationContext)
            with(io.github.pedrubik2000.kumapie.ui.LookFonts) { listOf(jpBig, ui, mono).forEach { runCatching { fonts.preload(it) } } }
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        io.github.pedrubik2000.kumapie.data.Backdrops.lastHero(this)?.let { image ->
            val m = resources.displayMetrics
            coil3.SingletonImageLoader.get(this).enqueue(coil3.request.ImageRequest.Builder(this).data(image)
                .size(m.widthPixels, m.heightPixels).scale(coil3.size.Scale.FILL).build())
        }
        io.github.pedrubik2000.kumapie.lang.CrashCollector.install(this)
        io.github.pedrubik2000.kumapie.data.Startup.updates(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_NAME, "kumapie-tv-")
        val settings = Settings(this)
        Restart.consume(settings)?.let(::startActivity)
        io.github.pedrubik2000.kumapie.data.AniListSync(settings.prefs).retry()
        io.github.pedrubik2000.kumapie.data.TitleLevels.start(applicationContext, BuildConfig.VERSION_NAME)
        fromAdb(intent, settings)
        io.github.pedrubik2000.kumapie.lang.DeviceSync.listen(applicationContext)
        window.decorView.postDelayed({ io.github.pedrubik2000.kumapie.lang.DeviceSync.schedule(applicationContext) }, 60000)
        if (settings.server.isBlank()) window.decorView.postDelayed({ io.github.pedrubik2000.kumapie.lang.JapaneseModel(applicationContext).warm() }, 15000)
        io.github.pedrubik2000.kumapie.lang.SeriesCharacters.pruneSoon(applicationContext)
        window.decorView.postDelayed({ Thread { io.github.pedrubik2000.kumapie.data.Playable.device }.start() }, 3000)
        if (settings.server.isBlank()) window.decorView.postDelayed({ if (!io.github.pedrubik2000.kumapie.data.Playing.holds()) Thread { io.github.pedrubik2000.kumapie.lang.AloneStream.prefetch(applicationContext, settings.prefs,
            io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs).goingNow()) }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start() }, 20000)
        io.github.pedrubik2000.kumapie.data.Jimaku.cache = cacheDir
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        setContent { KumapieTheme { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides io.github.pedrubik2000.kumapie.ui.TvScroll) { App(settings) } } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (fromAdb(intent, Settings(this))) recreate()
    }

    private fun fromAdb(intent: android.content.Intent?, settings: Settings): Boolean {
        var any = false
        intent?.getStringExtra("server")?.let { settings.server = it; any = true }
        intent?.getStringExtra("addon")?.let { a -> settings.addons = if (a.isBlank()) emptyList() else (settings.addons + a.trim()).distinct(); any = true }
        intent?.getStringExtra("jimaku")?.let { settings.jimakuKey = it; any = true }
        intent?.getStringExtra("dropcard")?.let { word -> intent.removeExtra("dropcard"); Thread { dropUnreviewed(applicationContext, word) }.start() }
        if (BuildConfig.DEBUG) intent?.getStringExtra("narrow")?.let { settings.prefs.edit().putBoolean(Restart.FORCE, it == "1").commit(); any = true }
        return any
    }

    private fun dropUnreviewed(context: android.content.Context, word: String) {
        val srs = io.github.pedrubik2000.kumapie.lang.Cards.get(context).srs
        val s = srs.store(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) ?: return android.util.Log.w("kumapie", "dropcard: no store").let { }
        val c = s.cardId(word)?.let(s::card) ?: return android.util.Log.i("kumapie", "dropcard: no card '$word'").let { }
        if (c.stability != null || s.counts(listOf(c.id)).isNotEmpty()) return android.util.Log.w("kumapie", "dropcard: '$word' was reviewed, kept").let { }
        val done = srs.update(c.note, emptyMap(), (c.tags + " " + kumahub.srs.Srs.DELETED).trim())
        android.util.Log.i("kumapie", "dropcard: '$word' card ${c.id} note ${c.note} deleted: $done")
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        io.github.pedrubik2000.kumapie.ui.Pad.seen(event)
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun App(settings: Settings) {
    val reopen = remember { io.github.pedrubik2000.kumapie.ui.SettingsFocus.run { reopen.also { reopen = false; if (!it) returning = false } } }
    val context = androidx.compose.ui.platform.LocalContext.current
    var server by remember { mutableStateOf(settings.server) }
    var onboarded by remember { mutableStateOf(io.github.pedrubik2000.kumapie.data.Startup.onboarded(settings.prefs.all)) }
    LaunchedEffect(server, onboarded) { if (server.isEmpty() && onboarded) io.github.pedrubik2000.kumapie.ui.startJapaneseDictionaries(context, settings) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home).apply { if (reopen) add(Screen.Settings) } }
    var update by remember { mutableStateOf<Updater.Release?>(null) }

    LaunchedEffect(Unit) {
        update = io.github.pedrubik2000.kumapie.data.Startup.update(BuildConfig.DEBUG)
    }
    BackHandler(enabled = stack.size > 1) { stack.pop() }
    LaunchedEffect(io.github.pedrubik2000.kumapie.ui.OpenTitle.found) {
        io.github.pedrubik2000.kumapie.ui.OpenTitle.found?.let { if (!(io.github.pedrubik2000.kumapie.ui.OpenTitle.back && stack.last() is Screen.Discover)) stack.add(Screen.Discover(it)) }
        io.github.pedrubik2000.kumapie.ui.OpenTitle.found = null
        io.github.pedrubik2000.kumapie.ui.OpenTitle.back = false
    }
    val gate = io.github.pedrubik2000.kumapie.data.Startup.gate(server, onboarded)
    io.github.pedrubik2000.kumapie.ui.ExitOnSecondBack(enabled = stack.size == 1 && gate == Gate.APP)

    Box(Modifier.fillMaxSize().background(Colors.background)
        .onBackKey(enabled = stack.size > 1) { stack.pop() }) {
        when {
            gate == Gate.ONBOARDING -> io.github.pedrubik2000.kumapie.ui.TvOnboarding(settings, onDone = { server = settings.server; onboarded = true })
            server.isEmpty() -> AloneScreens(settings, stack, onSaved = { server = settings.server }, onUpdate = { update = it })
            else -> PcScreens(settings, server, stack, onSaved = { server = settings.server }, onUpdate = { update = it })
        }
        update?.let { UpdateDialog(it, onClose = { update = null }) }
        io.github.pedrubik2000.kumapie.ui.TvAllowPrompt(hold = stack.lastOrNull() is Screen.Player, onSettings = { stack.add(Screen.Settings) })
        io.github.pedrubik2000.kumapie.ui.TvCrashPrompt(show = gate == Gate.APP && stack.lastOrNull() == Screen.Home)
    }
}

@Composable
private fun AloneScreens(settings: Settings, stack: androidx.compose.runtime.snapshots.SnapshotStateList<Screen>, onSaved: () -> Unit, onUpdate: (Updater.Release) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val homeMemory = remember { io.github.pedrubik2000.kumapie.ui.HomeMemory() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val aloneApi = remember(settings.addons) { io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs) }
    LaunchedEffect(Unit) { io.github.pedrubik2000.kumapie.ui.moveAloneLang(settings); Tr.use(settings.menuLanguage) }
    StackEntry(stack.last()) { when (stack.last()) {
        Screen.Settings -> SettingsScreen(settings, aloneApi, stack.railNav(), onButtons = { stack.add(Screen.Buttons) },
            onSaved = onSaved, onUpdate = onUpdate)
        Screen.Buttons -> ButtonsScreen(settings)
        Screen.Stats -> StatsScreen({ io.github.pedrubik2000.kumapie.lang.Progress.of(context).stats() }, onSettings = { stack.goTop(Screen.Settings) }, aloneApi, stack.railNav())
        is Screen.Review -> (stack.last() as Screen.Review).let { r -> io.github.pedrubik2000.kumapie.ui.ReviewScreen(io.github.pedrubik2000.kumapie.lang.ownReview(context, r.lang, reviewedOnly = r.then != null), aloneApi, stack.railNav(r.lang), r.lang, server = false,
            then = r.then?.let { (s, e) -> io.github.pedrubik2000.kumapie.ui.ReviewThen(e.number) { stack.pop(); playOrOpen(context, settings.prefs, e) { stack.add(Screen.Discover(io.github.pedrubik2000.kumapie.data.streamFound(s, e))) } } }) }
        is Screen.Discover -> {
            val addons = aloneApi
            io.github.pedrubik2000.kumapie.ui.DiscoverScreen(addons, settings, (stack.last() as Screen.Discover).open, onHome = { while (stack.size > 1) stack.removeAt(stack.lastIndex) },
                onReview = { stack.goTop(Screen.Review("ja")) }, onSettings = { stack.goTop(Screen.Settings) }, onLibrary = { stack.goTop(Screen.Library) }, onStats = { stack.goTop(Screen.Stats) }, onDiscover = { stack.goTop(Screen.Discover()) })
        }
        Screen.Library -> io.github.pedrubik2000.kumapie.ui.LibraryScreen(aloneApi, settings,
            onHome = { while (stack.size > 1) stack.removeAt(stack.lastIndex) }, onDiscover = { stack.goTop(Screen.Discover()) }, onReview = { stack.goTop(Screen.Review("ja")) },
            onSettings = { stack.goTop(Screen.Settings) }, onOpen = { stack.add(Screen.Discover(it)) }, onStats = { stack.goTop(Screen.Stats) })
        else -> HomeScreen(aloneApi, settings, "",
            onShow = { s -> stack.add(Screen.Discover(io.github.pedrubik2000.kumapie.data.streamFound(s, s.episodes.first()))) },
            onPlay = { s, e -> playOrOpen(context, settings.prefs, e) { stack.add(Screen.Discover(io.github.pedrubik2000.kumapie.data.streamFound(s, e))) } },
            onPlayNow = { s, e -> playOrPick(context, settings.prefs, aloneApi, s, e, scope) { stack.add(Screen.Discover(io.github.pedrubik2000.kumapie.data.streamFound(s, e))) } },
            onSettings = { stack.goTop(Screen.Settings) }, onStats = { stack.goTop(Screen.Stats) }, onReview = { stack.goTop(Screen.Review(it)) },
            onDiscover = { stack.goTop(Screen.Discover()) }, onDiscovered = { stack.add(Screen.Discover(it)) }, onLibrary = { stack.goTop(Screen.Library) }, memory = homeMemory, reviewFirst = { s, e -> stack.goTop(Screen.Review("ja", s to e)) })
    } }
    if (stack.last().let { it == Screen.Home || it is Screen.Discover }) io.github.pedrubik2000.kumapie.ui.RdMissingLine(settings) { stack.add(Screen.Settings) }
}

@Composable
private fun PcScreens(settings: Settings, server: String, stack: androidx.compose.runtime.snapshots.SnapshotStateList<Screen>, onSaved: () -> Unit, onUpdate: (Updater.Release) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember {
        settings.profile = PERSON
        Tr.use(settings.menuLanguage)
        settings.speaks = if (Tr.spanish) "es" else "en"
    }
    val homeMemory = remember(server) { io.github.pedrubik2000.kumapie.ui.HomeMemory() }
    val api = remember(server) { Api(server, PERSON) }
    LaunchedEffect(api) { api.findLan() }
    val screen = stack.last()
    StackEntry(screen) { when (screen) {
        Screen.Home -> HomeScreen(api, settings, PERSON,
            onShow = { stack.add(Screen.ShowEpisodes(it)) }, onPlay = { s, e ->
                when (val r = io.github.pedrubik2000.kumapie.data.route(s, e, hasPc = true)) {
                    io.github.pedrubik2000.kumapie.data.Route.Player -> if (Restart.owed) context.startActivity(StreamActivity.restartIntent(context)) else stack.add(Screen.Player(s, e))
                    is io.github.pedrubik2000.kumapie.data.Route.Watch -> context.startActivity(StreamActivity.intent(context, r.query))
                    is io.github.pedrubik2000.kumapie.data.Route.Discover -> stack.add(Screen.Discover(r.found))
                }
            },
            onSettings = { stack.goTop(Screen.Settings) }, onStats = { stack.goTop(Screen.Stats) },
            onReview = { stack.goTop(Screen.Review(it)) }, onDiscover = { stack.goTop(Screen.Discover()) },
            onDiscovered = { stack.add(Screen.Discover(it)) }, onLibrary = { stack.goTop(Screen.Library) }, memory = homeMemory)
        is Screen.Discover -> io.github.pedrubik2000.kumapie.ui.DiscoverScreen(api, settings, screen.open, onHome = { while (stack.size > 1) stack.removeAt(stack.lastIndex) },
            onReview = { stack.goTop(Screen.Review("ja")) }, onSettings = { stack.goTop(Screen.Settings) }, onLibrary = { stack.goTop(Screen.Library) }, onStats = { stack.goTop(Screen.Stats) }, onDiscover = { stack.goTop(Screen.Discover()) })
        Screen.Library -> io.github.pedrubik2000.kumapie.ui.LibraryScreen(api, settings,
            onHome = { while (stack.size > 1) stack.removeAt(stack.lastIndex) }, onDiscover = { stack.goTop(Screen.Discover()) }, onReview = { stack.goTop(Screen.Review("ja")) },
            onSettings = { stack.goTop(Screen.Settings) }, onOpen = { stack.add(Screen.Discover(it)) }, onStats = { stack.goTop(Screen.Stats) })
        is Screen.Review -> io.github.pedrubik2000.kumapie.ui.ReviewScreen(io.github.pedrubik2000.kumapie.ui.pcReview(api, screen.lang), api, stack.railNav(screen.lang), screen.lang)
        Screen.Stats -> StatsScreen({ api.stats() }, onSettings = { stack.goTop(Screen.Settings) }, api, stack.railNav())
        is Screen.ShowEpisodes -> ShowScreen(api, settings, screen.show, onEpisode = { s, e -> if (Restart.owed) context.startActivity(StreamActivity.restartIntent(context)) else stack.add(Screen.Player(s, e)) })
        is Screen.Player -> PlayerScreen(api, settings, screen.show, screen.episode,
            onClose = { stack.pop(); if (Restart.wanted(settings)) context.startActivity(StreamActivity.restartIntent(context)) })
        Screen.Buttons -> ButtonsScreen(settings)
        Screen.Settings -> SettingsScreen(settings, api, stack.railNav(), onButtons = { stack.add(Screen.Buttons) },
            onSaved = onSaved, onUpdate = onUpdate)
    } }
}
