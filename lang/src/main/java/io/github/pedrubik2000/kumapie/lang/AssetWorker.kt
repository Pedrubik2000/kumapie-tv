package io.github.pedrubik2000.kumapie.lang

import android.app.NotificationChannel
import io.github.pedrubik2000.kumapie.i18n.tr
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

abstract class AssetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    abstract val what: String
    abstract val notificationId: Int
    abstract suspend fun run()
    open val showAtStart = true

    override suspend fun doWork(): Result {
        if (showAtStart) runCatching { setForeground(foreground(0f)) }
        return try {
            withContext(Dispatchers.IO) { run() }
            Result.success()
        } catch (e: IOException) {
            Log.w("kumapie", "$what: $e")
            if (runAttemptCount < 8) Result.retry() else Result.failure(workDataOf(ERROR to (e.message ?: tr("network error"))))
        }
    }

    protected suspend fun fetch(url: String, part: File, share: Float = 0.9f, quiet: Boolean = false) =
        fetchResumable(url, part, { isStopped }) { done, total ->
            if (total > 0 && !quiet) runBlocking { report(tr("Downloading: %1\$d of %2\$d MB", done / 1_000_000, total / 1_000_000), share * done / total) }
        }

    private var lastReport = 0L

    protected suspend fun report(stage: String, progress: Float) {
        val now = System.currentTimeMillis()
        if (now - lastReport < 700) return
        lastReport = now
        setProgress(workDataOf(STAGE to stage))
        runCatching { setForeground(foreground(progress)) }
    }

    private fun foreground(progress: Float): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Downloads"), NotificationManager.IMPORTANCE_LOW))
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(tr("Downloading %s", what))
            .setProgress(100, (progress * 100).toInt(), false)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val STAGE = "stage"
        const val ERROR = "error"
        private const val CHANNEL = "downloads"
        const val USER_AGENT = "kumapie/1 (https://github.com/Pedrubik2000/kumapie-tv)"

        fun state(work: WorkManager, name: String): Flow<String?> = work.getWorkInfosForUniqueWorkFlow(name).map { infos ->
            val info = infos.firstOrNull() ?: return@map null
            when (info.state) {
                WorkInfo.State.RUNNING -> info.progress.getString(STAGE) ?: tr("Starting…")
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> tr("Waiting for a connection…")
                WorkInfo.State.FAILED -> tr("Failed: %s", info.outputData.getString(ERROR) ?: tr("unknown error"))
                else -> null
            }
        }
    }
}
