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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object DictFollowJob {
    private const val WORK = "dict-follow"

    fun here(context: Context) = ".mobile" in context.packageName

    fun start(context: Context) {
        val app = context.applicationContext
        if (!here(app) || QuickSync.peer(Settings(app)) == null) return
        runCatching {
            WorkManager.getInstance(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<DictFollowWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresStorageNotLow(true).build()).build())
        }
    }

    suspend fun run(context: Context, stop: () -> Boolean): Int {
        val settings = Settings(context)
        val peer = QuickSync.peer(settings) ?: return 0
        val dicts = YomitanDictionaries.get(context)
        return dicts.work.withLock {
            DictFollow.pass(dicts, settings.prefs, DeviceSync.withPort(peer.address), Progress.of(context).device, peer.secret, peer.name, { Log.i("kumapie", it) }, stop)
        }
    }
}

class DictFollowWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { runCatching { DictFollowJob.run(applicationContext) { isStopped } }.onFailure { Log.i("kumapie", "dictionaries: stopped, the next sync continues: ${it.message}") } }
        return Result.success()
    }
}
