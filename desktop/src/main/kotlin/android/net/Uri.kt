package android.net

import java.io.File

class Uri private constructor(val file: File) {
    val lastPathSegment: String get() = file.name

    companion object {
        fun fromFile(file: File) = Uri(file)

        fun encode(s: String, allow: String = ""): String =
            java.net.URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20").let { e ->
                allow.fold(e) { a, c -> a.replace(java.net.URLEncoder.encode(c.toString(), Charsets.UTF_8), c.toString()) }
            }
    }
}
