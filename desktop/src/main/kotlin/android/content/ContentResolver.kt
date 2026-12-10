package android.content

import android.database.Cursor
import android.net.Uri
import java.io.InputStream

class ContentResolver {
    fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    fun openInputStream(uri: Uri): InputStream? = uri.file.inputStream()
}
