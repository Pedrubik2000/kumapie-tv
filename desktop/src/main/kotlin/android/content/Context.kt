package android.content

import io.github.pedrubik2000.kumapie.lang.replaceText
import io.github.pedrubik2000.kumapie.settings.SettingsStore

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files

open class Context {
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = SharedPreferences.open(name)

    val filesDir: File get() = File(dataDir, "files").apply { mkdirs() }
    val applicationContext: Context get() = this
    fun getExternalFilesDir(type: String?): File? = null
    val cacheDir: File get() = File(dataDir, "cache").apply { mkdirs() }

    companion object {
        const val MODE_PRIVATE = 0
        val dataDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "kumapie")
    }
}

class SharedPreferences internal constructor(private val file: File) : SettingsStore {
    private val map = mutableMapOf<String, Any?>()
    private var loaded = Files.notExists(file.toPath())

    init {
        load()
    }

    private fun load(): Boolean {
        if (!loaded) {
            try {
                map.putAll(JSONObject(file.readText()).toMap())
                loaded = true
            } catch (e: Exception) {
                System.err.println("kumapie: cannot read ${file.name}: ${e.javaClass.simpleName}")
            }
        }
        return loaded
    }

    override fun snapshot(): Map<String, Any?> = synchronized(map) {
        if (!load()) throw IOException("Cannot read ${file.name}")
        all
    }

    override fun commit(changes: Map<String, Any?>): Boolean = synchronized(map) {
        if (!load()) return false
        save(map.toMutableMap(), changes)
    }

    private fun save(next: MutableMap<String, Any?>, changes: Map<String, Any?>): Boolean {
        changes.forEach { (k, v) ->
            if (v == null) next.remove(k) else next[k] = if (v is Set<*>) v.toList() else v
        }
        try {
            file.replaceText(JSONObject(next.mapValues { (_, v) -> if (v is List<*>) JSONArray(v) else v }).toString())
        } catch (e: IOException) {
            System.err.println("kumapie: cannot save ${file.name}: ${e.javaClass.simpleName}")
            return false
        }
        map.clear()
        map.putAll(next)
        return true
    }

    val all: Map<String, *> get() = synchronized(map) {
        load()
        map.mapValues { (_, v) -> if (v is List<*>) v.map { it.toString() }.toSet() else v }
    }
    fun contains(key: String) = synchronized(map) { load() && key in map }
    fun getString(key: String, default: String?): String? = get(key) as? String ?: default
    fun getBoolean(key: String, default: Boolean): Boolean = get(key) as? Boolean ?: default
    fun getInt(key: String, default: Int): Int = (get(key) as? Number)?.toInt() ?: default
    fun getLong(key: String, default: Long): Long = (get(key) as? Number)?.toLong() ?: default
    fun getFloat(key: String, default: Float): Float = (get(key) as? Number)?.toFloat() ?: default
    fun getStringSet(key: String, default: Set<String>?): Set<String>? = (get(key) as? List<*>)?.map { it.toString() }?.toSet() ?: default
    fun edit() = Editor()

    private fun get(key: String) = synchronized(map) { load(); map[key] }

    inner class Editor {
        private val readable = synchronized(map) { loaded }
        private val puts = mutableMapOf<String, Any?>()
        private var clear = false
        fun putString(key: String, value: String?) = apply { puts[key] = value }
        fun putBoolean(key: String, value: Boolean) = apply { puts[key] = value }
        fun putInt(key: String, value: Int) = apply { puts[key] = value }
        fun putLong(key: String, value: Long) = apply { puts[key] = value }
        fun putFloat(key: String, value: Float) = apply { puts[key] = value }
        fun putStringSet(key: String, value: Set<String>?) = apply { puts[key] = value?.toList() }
        fun remove(key: String) = apply { puts[key] = null }
        fun clear() = apply { clear = true }
        fun commit(): Boolean = synchronized(map) {
            readable && save(if (clear) mutableMapOf() else map.toMutableMap(), puts)
        }
        fun apply() {
            if (!commit()) throw IOException("Cannot save ${file.name}")
        }
    }

    companion object {
        private val open = mutableMapOf<String, SharedPreferences>()
        fun open(name: String) = synchronized(open) {
            open.getOrPut(name) { SharedPreferences(File(Context.dataDir, "prefs/$name.json")) }
        }
    }
}
