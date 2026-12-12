package android.util

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class AtomicFile(private val file: File) {
    private val tmp = File(file.path + ".tmp")

    fun startWrite(): FileOutputStream = FileOutputStream(tmp)
    fun finishWrite(out: FileOutputStream) { out.fd.sync(); out.close(); Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    fun failWrite(out: FileOutputStream) { out.close(); tmp.delete() }
}
