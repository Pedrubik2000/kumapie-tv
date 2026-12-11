package io.github.pedrubik2000.kumapie.mobile.local

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.NotEnoughSpace
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.ShareClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

class CopyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val turn = inputData.getLong(TURN, 0)
        synchronized(waiting) { waiting.add(turn) }
        try {
            while (synchronized(waiting) { waiting.first() } != turn || !one.tryLock()) kotlinx.coroutines.delay(WAIT_MS)
            return try { withContext(Dispatchers.IO) { copy() } } finally { one.unlock() }
        } finally { synchronized(waiting) { waiting.remove(turn) } }
    }

    private suspend fun copy(): Result {
        val meta = SavedEpisodes.Meta.of(JSONObject(inputData.getString(META) ?: return Result.failure()))
        val store = SavedEpisodes.of(applicationContext)
        if (store.get(meta.id) != null) return Result.success()
        val open = inputData.getString(URL)?.let(ShareClient::fromUrl) ?: DeviceSync.with(io.github.pedrubik2000.kumapie.data.Settings(applicationContext))
            ?.let { ShareClient.fromPeer(DeviceSync.withPort(it.address), Progress.of(applicationContext).device, it.secret, meta.id) } ?: return Result.failure()
        val name = "${meta.show} ${meta.number}"
        runCatching { setForeground(info(name, 0f)) }
        var last = 0L
        return try {
            ShareClient.download(store, meta, open, { isStopped }) { have, total ->
                val now = System.currentTimeMillis()
                if (total > 0 && now - last > REPORT_MS) {
                    last = now
                    val f = have.toFloat() / total
                    setProgressAsync(workDataOf(PROGRESS to f))
                    runCatching { setForegroundAsync(info(name, f)) }
                }
            }
            fails().edit().remove(meta.id).apply()
            manager().cancel(SPACE_ID)
            Result.success()
        } catch (_: NotEnoughSpace) {
            note(SPACE_ID, tr("Not enough space"), name)
            Result.retry()
        } catch (_: IOException) {
            val n = fails().getInt(meta.id, 0) + 1
            if (n < RETRIES) { fails().edit().putInt(meta.id, n).apply(); Result.retry() }
            else Result.failure().also { fails().edit().remove(meta.id).apply(); note(FAILED_ID + meta.id.hashCode() % NOTES, tr("Couldn't copy %s", name), "") }
        }
    }

    private fun fails() = applicationContext.getSharedPreferences("copy_fails", Context.MODE_PRIVATE)

    private fun note(id: Int, title: String, text: String) = manager().notify(id, NotificationCompat.Builder(applicationContext, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle(title).setContentText(text).build())

    private fun manager(): NotificationManager = applicationContext.getSystemService(NotificationManager::class.java).also {
        if (it.getNotificationChannel(CHANNEL) == null) it.createNotificationChannel(NotificationChannel(CHANNEL, tr("Downloads"), NotificationManager.IMPORTANCE_LOW))
    }

    private fun info(name: String, progress: Float): ForegroundInfo {
        manager()
        val n = NotificationCompat.Builder(applicationContext, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(tr("Copying %s", name)).setProgress(100, (progress * 100).toInt(), false).setOngoing(true).setSilent(true)
            .addAction(android.R.drawable.ic_delete, tr("Cancel"), WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(NOTE_ID, n)
    }

    companion object {
        private const val META = "meta"
        private const val URL = "url"
        private const val PROGRESS = "progress"
        private const val TAG = "copy"
        private const val CHANNEL = "downloads"
        private const val NOTE_ID = 996
        private const val SPACE_ID = 995
        private const val FAILED_ID = 2000
        private const val NOTES = 500
        private const val REPORT_MS = 700L
        private const val RETRIES = 5
        private const val TURN = "turn"
        private const val WAIT_MS = 500L
        private val one = Mutex()
        private val waiting = java.util.TreeSet<Long>()

        private fun name(id: String) = "copy-$id"

        fun copy(context: Context, meta: SavedEpisodes.Meta, url: String?) {
            WorkManager.getInstance(context).enqueueUniqueWork(name(meta.id), ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<CopyWorker>()
                .setInputData(workDataOf(META to meta.json().toString(), URL to url, TURN to System.nanoTime()))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresStorageNotLow(true).build()).addTag(TAG).build())
        }

        fun cancel(context: Context, id: String) = WorkManager.getInstance(context).cancelUniqueWork(name(id))

        fun progress(context: Context, id: String): Flow<Float?> = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(name(id))
            .map { l -> l.firstOrNull { !it.state.isFinished }?.progress?.getFloat(PROGRESS, 0f) }
    }
}
