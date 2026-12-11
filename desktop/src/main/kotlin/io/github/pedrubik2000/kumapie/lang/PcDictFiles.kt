package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.net.Uri
import java.io.InputStream

@Suppress("UNUSED_PARAMETER")
internal fun pickedName(context: Context, uri: Uri): String = uri.file.name

@Suppress("UNUSED_PARAMETER")
internal fun openPicked(context: Context, uri: Uri): InputStream = uri.file.inputStream()

@Suppress("UNUSED_PARAMETER")
internal fun zipsInTree(context: Context, tree: Uri): List<Uri> = tree.file.walk().filter { it.isFile && it.extension.equals("zip", true) }.sortedBy { it.path }.map { Uri.fromFile(it) }.toList()
