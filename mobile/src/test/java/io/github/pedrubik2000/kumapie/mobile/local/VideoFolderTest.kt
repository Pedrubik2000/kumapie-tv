package io.github.pedrubik2000.kumapie.mobile.local

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VideoFolderTest {
    class Videos : ContentProvider() {
        var denied = false
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
            if (denied) throw SecurityException()
            return MatrixCursor(requireNotNull(projection)).apply {
                when (DocumentsContract.getDocumentId(uri)) {
                    "root" -> addRow(arrayOf("nested", "Show", Document.MIME_TYPE_DIR))
                    "nested" -> {
                        addRow(arrayOf("file:1", "E01.mp4", "video/mp4"))
                        addRow(arrayOf("other", "info.txt", "text/plain"))
                    }
                }
            }
        }
    }

    @Test fun scansPersistedTreeAndDropsFilesWhenAccessIsLost() = runBlocking {
        val provider = Robolectric.setupContentProvider(Videos::class.java, "videos.test")
        val context = RuntimeEnvironment.getApplication()
        val settings = Settings(context)
        val tree = DocumentsContract.buildTreeDocumentUri("videos.test", "root")
        val folder = VideoFolder(context.contentResolver, settings)
        folder.choose(tree)
        folder.match("show|1", Found("kitsu:42", "series", "Show", "", ""))
        val restored = VideoFolder(context.contentResolver, settings)
        val discovery = Addons(emptyList(), settings.prefs)
        assertEquals(tree, restored.tree)
        restored.refresh(discovery)
        assertFalse(restored.failed)
        assertEquals(1, restored.groups.size)
        assertEquals(DocumentsContract.buildDocumentUriUsingTree(tree, "file:1").toString(), restored.query("kitsu:42:1")?.get("url"))
        provider.denied = true
        restored.refresh(discovery)
        assertTrue(restored.failed)
        assertNull(restored.query("kitsu:42:1"))
        restored.choose(null)
        assertNull(settings.prefs.getString("local_folder", null))
        listOf("local_folder", "local_match", "local_miss").forEach { assertNull(SettingsSync.name(it)) }
    }
}
