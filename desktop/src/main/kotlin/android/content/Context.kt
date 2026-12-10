package android.content

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

open class Context {
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = SharedPreferences.open(name)

    val filesDir: File get() = File(dataDir, "files").apply { mkdirs() }
    val applicationContext: Context get() = this
    val contentResolver = ContentResolver()
    fun getExternalFilesDir(type: String?): File? = null
    val cacheDir: File get() = File(dataDir, "cache").apply { mkdirs() }

    companion object {
        const val MODE_PRIVATE = 0
        val dataDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "kumapie")
    }
}

class SharedPreferences private constructor(private val file: File) {
    private val map: MutableMap<String, Any?> = runCatching { JSONObject(file.readText()).toMap() }.getOrNull() ?: mutableMapOf()

    val all: Map<String, *> get() = synchronized(map) { map.mapValues { (_, v) -> if (v is List<*>) v.map { it.toString() }.toSet() else v } }
    fun contains(key: String) = synchronized(map) { key in map }
    fun getString(key: String, default: String?): String? = get(key) as? String ?: default
    fun getBoolean(key: String, default: Boolean): Boolean = get(key) as? Boolean ?: default
    fun getInt(key: String, default: Int): Int = (get(key) as? Number)?.toInt() ?: default
    fun getLong(key: String, default: Long): Long = (get(key) as? Number)?.toLong() ?: default
    fun getFloat(key: String, default: Float): Float = (get(key) as? Number)?.toFloat() ?: default
    fun getStringSet(key: String, default: Set<String>?): Set<String>? = (get(key) as? List<*>)?.map { it.toString() }?.toSet() ?: default
    fun edit() = Editor()

    private fun get(key: String) = synchronized(map) { map[key] }

    inner class Editor {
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
            if (clear) map.clear()
            puts.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
            file.parentFile.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONObject(map.mapValues { (_, v) -> if (v is List<*>) JSONArray(v) else v }).toString())
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            true
        }
        fun apply() { commit() }
    }

    companion object {
        private val open = mutableMapOf<String, SharedPreferences>()
        fun open(name: String) = synchronized(open) {
            open.getOrPut(name) { SharedPreferences(File(Context.dataDir, "prefs/$name.json")) }
        }
    }
}
