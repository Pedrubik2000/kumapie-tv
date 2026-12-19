package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kumahub.settings.QuickSettings
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object QuickSync {
    private const val WORK = "quick-settings"
    private const val SINCE = "quick_since"
    private const val GAP_S = 5L
    private val gate = QuickSettings.Gate()
    private val pool = Executors.newSingleThreadExecutor { Thread(it, "quick-settings").apply { isDaemon = true } }

    private const val TEST_HUB = "10.0.2.2:"

    internal fun peer(settings: Settings) = DeviceSync.with(settings)?.takeIf { !DeviceSync.EMULATOR || it.address.startsWith(TEST_HUB) }

    fun pending(context: Context, key: String): Boolean =
        SettingsSync.pending(Settings(context).prefs, File(File(context.filesDir, "devices"), "settings.json"), key)

    fun changed(context: Context) {
        val app = context.applicationContext
        if (peer(Settings(app)) == null) return
        runCatching {
            WorkManager.getInstance(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<QuickSyncWorker>()
                .setInitialDelay(GAP_S, TimeUnit.SECONDS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        }
    }

    fun front(context: Context): Boolean {
        val app = context.applicationContext
        if (peer(Settings(app)) == null || !gate.pass()) return false
        pool.execute { exchange(app) }
        return true
    }

    fun exchange(context: Context): Boolean {
        val settings = Settings(context)
        val peer = peer(settings) ?: return false
        val hub = DeviceSync.withPort(peer.address)
        val device = Progress.of(context).device
        var took = emptySet<String>()
        val ok = runBlocking {
            DeviceSync.lock.withLock {
                val part = DeviceSync.files(context).parts.settings
                QuickSettings.exchange(hub, device, settings.prefs.getString(SINCE, null), { settings.prefs.edit().putString(SINCE, it).apply() },
                    { part.out(false) as JSONObject }, { took = part.take(it) }) { QuickSettings.http(hub, device, peer.secret, it) }
            }
        }
        if (took.any { it.startsWith(DictFollow.REMOVED) }) DictFollowJob.start(context)
        if ("ui_lang" in took) io.github.pedrubik2000.kumapie.i18n.Tr.use(settings.menuLanguage)
        if ("speaks" in took || "ui_lang" in took) io.github.pedrubik2000.kumapie.data.Lang.speaker = settings.speaks
        Log.i("kumapie", "quick settings: " + if (ok) "with ${peer.name} · took $took" else "${peer.name} not reached, kept for the next sync")
        return ok
    }
}

class QuickSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { runCatching { QuickSync.exchange(applicationContext) } }
        return Result.success()
    }
}
