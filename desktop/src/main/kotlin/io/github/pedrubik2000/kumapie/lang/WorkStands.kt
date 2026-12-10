package io.github.pedrubik2000.kumapie.lang

import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class JapaneseModelWorker

object AssetWorker {
    const val USER_AGENT = "kumapie/1 (https://github.com/Pedrubik2000/kumapie-tv)"
    fun state(work: WorkManager, name: String): Flow<String?> = emptyFlow()
}
