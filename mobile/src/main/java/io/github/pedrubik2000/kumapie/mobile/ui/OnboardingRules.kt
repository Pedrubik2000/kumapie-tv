package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONObject

internal object SourcesRule {
    enum class Need { SOURCE, JIMAKU, NONE }

    fun streaming(rd: String, torrents: Boolean) = rd.isNotBlank() || torrents

    fun need(rd: String, torrents: Boolean, folder: Boolean, jimaku: String): Need = when {
        !streaming(rd, torrents) && !folder -> Need.SOURCE
        streaming(rd, torrents) && jimaku.isBlank() -> Need.JIMAKU
        else -> Need.NONE
    }
}

internal object CopiedList {
    private const val KEY = "onb_copied_lines"

    fun label(part: String) = when (part) {
        "anilist" -> "AniList"
        "keys" -> tr("Keys")
        "colouring" -> tr("Word colouring")
        "languages" -> tr("Languages")
        else -> part
    }

    fun save(prefs: SharedPreferences, summary: Map<String, String>, parts: Set<String>) {
        val o = JSONObject()
        summary.filterKeys { it in parts && it != Onboarding.SYNC }.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(KEY, o.toString()).apply()
    }

    fun lines(prefs: SharedPreferences): List<String> {
        val o = runCatching { JSONObject(prefs.getString(KEY, "{}").orEmpty()) }.getOrDefault(JSONObject())
        return listOf("anilist", "keys", "colouring", "languages").filter { o.has(it) }
            .map { p -> o.getString(p).let { if (it.isBlank()) label(p) else label(p) + ": " + it } }
    }

    fun clear(prefs: SharedPreferences) = prefs.edit().remove(KEY).apply()
}

internal object SetupAgain {
    val active = androidx.compose.runtime.mutableStateOf(false)

    fun start(prefs: SharedPreferences, peer: String) {
        Onboarding.reset(prefs)
        Onboarding.markDone(prefs, Onboarding.SYNC)
        prefs.edit().putString(Onboarding.HUB, peer).apply()
        CopiedList.clear(prefs)
        active.value = true
    }
}

internal object Ready {
    data class Line(val label: String, val value: String?, val section: String)

    fun lines(
        sync: String, ja: Boolean, plainWords: Boolean, dictionaries: Boolean, knownWords: Boolean, anilist: String,
        rd: Boolean, torrents: Boolean, folder: Boolean, jimaku: Boolean,
    ): List<Line> = buildList {
        add(Line(tr("Sync"), sync.ifEmpty { tr("This is the first device") }, Onboarding.SYNC))
        if (ja) add(Line(tr("Watching"), if (plainWords) tr("Plain subtitles") else tr("Colours on"), Onboarding.WATCHING))
        add(Line(tr("Looking up words"), tr("Installed").takeIf { dictionaries }, Onboarding.LOOKUP))
        if (ja) add(Line(tr("Known words"), tr("Ready").takeIf { knownWords }, Onboarding.REVIEW))
        add(Line("AniList", anilist.ifEmpty { null }, Onboarding.SHOWS))
        val sources = listOfNotNull("Real-Debrid".takeIf { rd }, tr("Torrents").takeIf { torrents }, tr("My folder").takeIf { folder })
        add(Line(tr("Video sources"), sources.joinToString(" + ").ifEmpty { null }, Onboarding.SOURCES))
        val streaming = SourcesRule.streaming(if (rd) "x" else "", torrents)
        add(Line("Jimaku", if (jimaku) tr("Key added") else if (!streaming) tr("Not needed") else null, Onboarding.SOURCES))
    }
}
