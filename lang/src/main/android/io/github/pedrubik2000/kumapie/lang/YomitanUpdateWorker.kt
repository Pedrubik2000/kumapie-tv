package io.github.pedrubik2000.kumapie.lang

import android.util.Log

class YomitanUpdateWorker(context: android.content.Context, params: androidx.work.WorkerParameters) :
    androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val lines = YomitanDictionaries.get(applicationContext).update()
        lines.forEach { Log.i("kumapie", "yomitan update: $it") }
        return Result.success()
    }

    companion object {
        fun schedule(context: android.content.Context) {
            val request = androidx.work.PeriodicWorkRequestBuilder<YomitanUpdateWorker>(7, java.util.concurrent.TimeUnit.DAYS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.UNMETERED).build())
                .build()
            androidx.work.WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("yomitan-update", androidx.work.ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
