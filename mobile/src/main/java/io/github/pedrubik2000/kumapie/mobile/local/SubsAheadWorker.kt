package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.Playing
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import io.github.pedrubik2000.kumapie.lang.SubsAhead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SubsAheadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (Jimaku.cache == null) Jimaku.cache = applicationContext.cacheDir
        val settings = Settings(applicationContext)
        val charging = whileCharging(applicationContext)
        SubsAhead.run(settings.prefs, SavedEpisodes.of(applicationContext), settings.jimakuKey, settings.songLyrics, { Playing.on }) {
            !isStopped && (!charging || plugged(applicationContext))
        }
        Result.success()
    }

    companion object {
        private const val WORK = "subs-ahead"
        private const val CHARGING = "subs_ahead_charging"
        private const val TABLET_DP = 600

        fun whileCharging(context: Context): Boolean =
            Settings(context).prefs.getBoolean(CHARGING, context.resources.configuration.smallestScreenWidthDp < TABLET_DP)

        fun setWhileCharging(context: Context, on: Boolean) {
            Settings(context).prefs.edit().putBoolean(CHARGING, on).apply()
            start(context, ExistingWorkPolicy.REPLACE)
        }

        private fun plugged(context: Context): Boolean = context.getSystemService(BatteryManager::class.java)?.isCharging == true

        fun start(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
            val c = context.applicationContext
            WorkManager.getInstance(c).enqueueUniqueWork(WORK, policy, OneTimeWorkRequestBuilder<SubsAheadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresCharging(whileCharging(c)).build()).build())
        }

        fun redo(context: Context, show: String, except: String?) {
            val settings = Settings(context)
            SubsAhead.redo(settings.prefs, SavedEpisodes.of(context).list(), show, except, settings.songLyrics)
            start(context)
        }
    }
}
