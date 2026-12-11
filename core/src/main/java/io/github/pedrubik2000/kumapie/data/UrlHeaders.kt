package io.github.pedrubik2000.kumapie.data

object UrlHeaders {
    @Volatile var of: (String) -> Map<String, String> = { emptyMap() }
}
