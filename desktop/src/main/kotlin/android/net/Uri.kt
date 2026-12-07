package android.net

object Uri {
    fun encode(s: String?): String? = s?.let { java.net.URLEncoder.encode(it, Charsets.UTF_8).replace("+", "%20") }
}
