package android.util

object Log {
    @JvmStatic fun i(tag: String, msg: String): Int { println("$tag: $msg"); return 0 }
    @JvmStatic fun d(tag: String, msg: String): Int = i(tag, msg)
    @JvmStatic @JvmOverloads fun w(tag: String, msg: String, e: Throwable? = null): Int = i(tag, "$msg${e?.let { " ($it)" } ?: ""}")
    @JvmStatic @JvmOverloads fun e(tag: String, msg: String, e: Throwable? = null): Int = w(tag, msg, e)
}
