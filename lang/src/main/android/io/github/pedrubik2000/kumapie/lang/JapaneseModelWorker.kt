package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pedrubik2000.kumapie.i18n.tr
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking

internal fun downloadJapaneseModel(context: Context, name: String) {
    val request = OneTimeWorkRequestBuilder<JapaneseModelWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)
}

internal fun japaneseModelState(context: Context, name: String): Flow<String?> = AssetWorker.state(WorkManager.getInstance(context), name)

class JapaneseModelWorker(context: Context, params: WorkerParameters) : AssetWorker(context, params) {
    private val model = JapaneseModel(context)
    override val what = tr("the Japanese dictionary")
    override val notificationId = 994
    override val showAtStart = false

    override suspend fun run() {
        val local = File(applicationContext.getExternalFilesDir(null) ?: applicationContext.filesDir, "local")
        JapaneseDownload.run(model.dic, local, model::splitter, { url, part, quiet -> runBlocking { fetch(url, part, quiet = quiet) } }) { stage, p -> runBlocking { report(stage, p) } }
    }
}
