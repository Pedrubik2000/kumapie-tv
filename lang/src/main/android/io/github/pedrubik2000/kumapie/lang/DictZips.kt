package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.net.Uri
import java.io.InputStream

internal fun pickedName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }

internal fun openPicked(context: Context, uri: Uri): InputStream? = context.contentResolver.openInputStream(uri)

internal fun zipsInTree(context: Context, tree: Uri): List<Uri> {
    val out = ArrayList<Pair<String, Uri>>()
    fun walk(docId: String, path: String) {
        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        context.contentResolver.query(children, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                if (c.getString(2) == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) walk(id, "$path$name/")
                else if (name.endsWith(".zip", true)) out += "$path$name" to android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id)
            }
        }
    }
    walk(android.provider.DocumentsContract.getTreeDocumentId(tree), "")
    return out.sortedBy { it.first }.map { it.second }
}
