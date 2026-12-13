package io.github.pedrubik2000.kumapie.mobile

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.DictOrder
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.lang.activeProfile
import io.github.pedrubik2000.kumapie.lang.profiles
import org.json.JSONArray
import java.io.File
import java.io.FileNotFoundException

internal object DictRows {
    val ALLOWED = mapOf(
        "app.kumahon" to "1ab292450fd9b9d6788c4315ff84f6ab6e17725dac069b06ebcd10f616d937c7",
        "app.kumahon.dev" to "33e879992202debe802aeb31d0f65ea9de3e7568058895c2183738a481e35ed6",
    )
    val COLUMNS = arrayOf("folder", "title", "lang", "kind", "revision", "rank", "on", "files")

    fun digest(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun requireAllowedCaller(context: android.content.Context) {
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return
        val packages = context.packageManager
        val allowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && packages.getPackagesForUid(uid).orEmpty().any { p ->
            ALLOWED[p]?.let { packages.hasSigningCertificate(p, digest(it), PackageManager.CERT_INPUT_SHA256) } == true
        }
        if (!allowed) throw SecurityException("caller is not an allowed app signed with its allowed certificate")
    }

    fun files(dir: File): List<String> = dir.listFiles()?.filter { it.isFile }?.map { it.name }?.sorted().orEmpty()

    fun rows(list: List<YomitanDictionaries.Dict>, files: (String) -> List<String>): List<Array<Any>> =
        list.filterNot { it.hidden }.mapIndexed { i, d ->
            arrayOf(d.folder, d.title, d.lang, d.kinds.replace(" · ", ","), d.revision, i, if (d.enabled) 1 else 0, JSONArray(files(d.folder)).toString())
        }

    fun file(base: File, list: List<YomitanDictionaries.Dict>, segments: List<String>): File? {
        if (segments.size != 3 || segments[0] != "dicts") return null
        val (folder, name) = segments[1] to segments[2]
        if (listOf(folder, name).any { it.isEmpty() || it == "." || it == ".." || '/' in it || '\\' in it }) return null
        if (list.none { !it.hidden && it.folder == folder }) return null
        val dir = File(base, folder)
        return File(dir, name).takeIf { name in files(dir) }
    }
}

class DictsProvider : ContentProvider() {
    private val dicts by lazy { YomitanDictionaries.get(requireNotNull(context)) }

    private fun requireAllowedCaller() = DictRows.requireAllowedCaller(requireNotNull(context))

    private fun visible() = Lang.ALL.flatMap { dicts.of(it) }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        requireAllowedCaller()
        val profiles = dicts.profiles()
        return when (uri.pathSegments) {
            listOf("dicts") -> {
                val id = uri.getQueryParameter("profile")?.takeIf { w -> profiles.any { it.id == w } } ?: dicts.activeProfile()
                val list = DictOrder.apply(visible(), profiles.firstOrNull { it.id == id }?.order)
                MatrixCursor(DictRows.COLUMNS).apply { DictRows.rows(list) { DictRows.files(File(dicts.base, it)) }.forEach(::addRow) }
            }
            listOf("profiles") -> MatrixCursor(arrayOf("id", "name", "active")).apply {
                val active = dicts.activeProfile()
                profiles.forEach { addRow(arrayOf<Any>(it.id, it.name, if (it.id == active) 1 else 0)) }
            }
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        requireAllowedCaller()
        if (mode != "r") throw SecurityException("read only")
        val file = DictRows.file(dicts.base, visible(), uri.pathSegments) ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
