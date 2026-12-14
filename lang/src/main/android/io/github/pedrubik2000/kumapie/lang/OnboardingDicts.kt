package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

object OnboardingDicts {
    data class State(val device: String, val done: Int, val total: Int, val failed: Boolean = false) {
        val line: String get() = when {
            failed -> tr("Couldn't copy the dictionaries from %s. Try again in Settings › Dictionaries.", device)
            done >= total -> tr("Dictionaries copied from %s", device)
            else -> tr("Copying dictionaries from %1\$s: %2\$d of %3\$d…", device, done, total)
        }
    }

    private val now = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> get() = now
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        val peer = DeviceSync.with(Settings(app)) ?: return
        val name = peer.name.ifEmpty { peer.address }
        job = scope.launch {
            val address = DeviceSync.withPort(peer.address)
            val me = Progress.of(app).device
            val dicts = YomitanDictionaries.get(app)
            val theirs = try {
                ShareClient.list(address, me, peer.secret).dicts
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("kumapie", "onboarding dictionaries: ${e.javaClass.simpleName}: ${e.message}")
                now.value = State(name, 0, 1, true)
                return@launch
            }
            dicts.work.withLock {
                val todo = DictTake.missing(dicts.all.value, theirs)
                if (todo.isEmpty()) { now.value = State(name, 1, 1); return@withLock }
                var failed = false
                todo.forEachIndexed { i, d ->
                    now.value = State(name, i, todo.size)
                    try {
                        DictTake.take(dicts, address, me, peer.secret, d, theirs) { _, _ -> }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("kumapie", "onboarding dictionary ${d.title}: ${e.message}")
                        failed = true
                    }
                }
                now.value = State(name, todo.size, todo.size, failed)
            }
        }
    }
}
