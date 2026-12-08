package io.github.pedrubik2000.kumapie.data

import android.content.Context
import kotlin.coroutines.cancellation.CancellationException

object Logos {
    private fun store(context: Context) = context.getSharedPreferences("logos", Context.MODE_PRIVATE)

    fun saved(context: Context, key: String): String? = store(context).getString(key, null)

    fun put(context: Context, key: String, logo: String) {
        if (logo.isNotEmpty() && saved(context, key) != logo) store(context).edit().putString(key, logo).apply()
    }

    suspend fun get(context: Context, key: String, ask: suspend () -> String): String? {
        saved(context, key)?.let { return it.ifEmpty { null } }
        if (Playing.holds()) return null
        val logo = try { ask() } catch (e: CancellationException) { throw e } catch (e: Exception) { return null }
        store(context).edit().putString(key, logo).apply()
        return logo.ifEmpty { null }
    }
}
