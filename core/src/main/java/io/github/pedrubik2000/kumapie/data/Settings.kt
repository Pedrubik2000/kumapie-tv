package io.github.pedrubik2000.kumapie.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Settings(context: Context) {
    val prefs = context.getSharedPreferences("kumapie", Context.MODE_PRIVATE)

    init {
        try {
            if (!prefs.contains(PLAIN_WORDS) || !prefs.contains(PAUSE_END_DEFAULT)) {
                val edit = prefs.edit()
                val saved = prefs.all
                if (PLAIN_WORDS !in saved) edit.putBoolean(PLAIN_WORDS, saved.isEmpty())
                if (PAUSE_END_DEFAULT !in saved) edit.putBoolean(PAUSE_END_DEFAULT, "onboarded" in saved || "desktop_setup_done" in saved)
                edit.apply()
            }
        } catch (failure: java.io.IOException) {
            System.err.println("Cannot save initial preferences: ${failure.javaClass.simpleName}")
        }
        io.github.pedrubik2000.kumapie.i18n.Tr.use(menuLanguage)
        Lang.speaker = speaks
    }

    var accent: String
        get() = prefs.getString("accent", "orange").orEmpty()
        set(value) = prefs.edit().putString("accent", value).apply()

    var owner: String
        get() = prefs.getString("owner", "") ?: ""
        set(value) = prefs.edit().putString("owner", value).apply()

    var speaks: String
        get() = menuLanguage.ifEmpty { if (java.util.Locale.getDefault().language == "es") "es" else "en" }
        set(value) { prefs.edit().putString("speaks", value).apply(); Lang.speaker = value }

    var menuLanguage: String
        get() = prefs.getString("ui_lang", "") ?: ""
        set(value) { prefs.edit().putString("ui_lang", value).apply(); io.github.pedrubik2000.kumapie.i18n.Tr.use(value); Lang.speaker = speaks }

    var addons: List<String>
        get() = prefs.getString("addons", "").orEmpty().lines().filter { it.isNotBlank() }
        set(value) = prefs.edit().putString("addons", value.joinToString("\n")).apply()

    var jimakuKey: String
        get() = prefs.getString("jimaku_key", "").orEmpty()
        set(value) = prefs.edit().putString("jimaku_key", value.trim()).apply()

    var tmdbKey: String
        get() = prefs.getString("tmdb_key", "").orEmpty()
        set(value) = prefs.edit().putString("tmdb_key", value.filterNot(Char::isWhitespace)).apply()

    var rdToken: String
        get() = prefs.getString("rd_token", "").orEmpty()
        set(value) = prefs.edit().putString("rd_token", value.trim()).apply()

    var torrents: Boolean
        get() = prefs.getBoolean(TORRENTS, false)
        set(value) = prefs.edit().putBoolean(TORRENTS, value).apply()

    fun streamTorrents(on: Boolean) {
        torrents = on
        if (on && addons.none { "torrentio.strem.fun" in it }) addons = addons + Addons.TORRENTIO_PLAIN
    }

    var anilist: String
        get() = prefs.getString(Addons.ANILIST, "").orEmpty()
        set(value) = prefs.edit().putString(Addons.ANILIST, value.trim()).apply()

    var anilistToken: String
        get() = prefs.getString("anilist_token", "").orEmpty()
        set(value) = prefs.edit().putString("anilist_token", value.trim()).putBoolean("anilist_logged_out", false).apply()

    var anilistFormat: String
        get() = prefs.getString("anilist_format", "POINT_10").orEmpty()
        set(value) = prefs.edit().putString("anilist_format", value).apply()

    val anilistLoggedOut: Boolean get() = prefs.getBoolean("anilist_logged_out", false)

    suspend fun <T> withAniList(block: suspend (String) -> T): T? {
        val token = anilistToken.ifEmpty { return null }
        return try { block(token) } catch (e: AniList.LoggedOut) {
            prefs.edit().putString("anilist_token", "").putBoolean("anilist_logged_out", true).apply()
            AniListSync.forget(prefs)
            throw e
        }
    }

    fun logOutAniList() {
        prefs.edit().putString("anilist_token", "").putBoolean("anilist_logged_out", false).apply()
        AniListSync.forget(prefs)
    }

    suspend fun logInAniList(token: String, who: suspend (String) -> Pair<String, String> = AniList::viewer): String {
        val (name, format) = who(token)
        if (!name.equals(prefs.getString("anilist_viewer", ""), ignoreCase = true)) AniListSync.forget(prefs)
        prefs.edit().putString("anilist_viewer", name).apply()
        anilistToken = token; anilistFormat = format; anilist = name
        return name
    }

    fun setSources(kitsu: Boolean, english: Boolean, rd: String) {
        if (rd.isNotBlank()) rdToken = rd
        addons = Addons.sources(addons, kitsu, english, rd, torrents)
    }

    var pauseAtSceneStart: Boolean
        get() = prefs.getBoolean("pause_at_scene_start", false)
        set(value) = prefs.edit().putBoolean("pause_at_scene_start", value).apply()

    var pauseAtSceneEnd: Boolean
        get() = prefs.getBoolean("pause_at_scene_end", prefs.getBoolean(PAUSE_END_DEFAULT, false))
        set(value) = prefs.edit().putBoolean("pause_at_scene_end", value).apply()

    var playThroughKnown: Boolean
        get() = prefs.getBoolean("play_through_known", false)
        set(value) = prefs.edit().putBoolean("play_through_known", value).apply()

    var plainWords: Boolean
        get() = prefs.getBoolean(PLAIN_WORDS, false)
        set(value) = prefs.edit().putBoolean(PLAIN_WORDS, value).apply()

    var songLyrics: Boolean
        get() = prefs.getBoolean(SONG_LYRICS, true)
        set(value) = prefs.edit().putBoolean(SONG_LYRICS, value).apply()

    var slow: Boolean
        get() = prefs.getBoolean("slow", false)
        set(value) = prefs.edit().putBoolean("slow", value).apply()

    var seekStep: Int
        get() = prefs.getInt("seek_step", 10)
        set(value) = prefs.edit().putInt("seek_step", value).apply()

    var skipSongs: String
        get() = prefs.getString("skip_songs", SKIP_OFF) ?: SKIP_OFF
        set(value) = prefs.edit().putString("skip_songs", value).apply()

    var subtitles: Subtitles
        get() = runCatching { Subtitles.valueOf(prefs.getString("subtitles", null)!!.replace("GERMAN", "TARGET")) }.getOrDefault(Subtitles.BOTH)
        set(value) = prefs.edit().putString("subtitles", value.name).apply()

    var upright: Boolean
        get() = prefs.getBoolean("upright_player", false)
        set(value) = prefs.edit().putBoolean("upright_player", value).apply()

    var blurUnwatched: Boolean
        get() = prefs.getBoolean("blur_unwatched", true)
        set(value) = prefs.edit().putBoolean("blur_unwatched", value).apply()

    var seriesCharacters: Boolean
        get() = prefs.getBoolean("series_characters", true)
        set(value) = prefs.edit().putBoolean("series_characters", value).apply()

    var showHelp: Boolean
        get() = prefs.getBoolean("show_help", true)
        set(value) = prefs.edit().putBoolean("show_help", value).apply()

    var japaneseFont: String
        get() = SubtitleStyleChanges.tick.let { prefs.getString("ja_font", "") ?: "" }
        set(value) { prefs.edit().putString("ja_font", value).apply(); SubtitleStyleChanges.tick++ }

    var subtitleStyle: SubtitleStyle
        get() = SubtitleStyleChanges.tick.let { SubtitleStyle.decode(prefs.getString("sub_style", null)) }
        set(value) { prefs.edit().putString("sub_style", value.encode()).apply(); SubtitleStyleChanges.tick++ }

    var subtitleStyleOpen by mutableStateOf(false)

    fun resetSubtitleStyle() {
        subtitleStyle = SubtitleStyle()
        japaneseFont = ""
    }

    var homeClassic: Boolean
        get() = prefs.getString("home_style", "netflix") == "classic"
        set(value) = prefs.edit().putString("home_style", if (value) "classic" else "netflix").apply()

    var homeFade: Boolean
        get() = true
        set(value) = prefs.edit().putBoolean("home_fade", value).apply()

    var popupWidth: Int
        get() = prefs.getInt("popup_width", 460)
        set(value) = prefs.edit().putInt("popup_width", value).apply()

    var popupHeight: Int
        get() = prefs.getInt("popup_height", 650)
        set(value) = prefs.edit().putInt("popup_height", value).apply()

    var frequencyStyle: String
        get() = prefs.getString("frequency_style", "bar")?.takeIf { it == "lists" } ?: "bar"
        set(value) = prefs.edit().putString("frequency_style", value).apply()

    var ankiSource: String
        get() = AnkiSource.stored(prefs.getString("anki_source", AnkiSource.NONE))
        set(value) = prefs.edit().putString("anki_source", value).apply()

    var ankiKnownDays: Int
        get() = prefs.getInt("anki_known_days", kumahub.words.AnkiKnown.DEFAULT_DAYS).takeIf { it in AnkiSource.DAY_CHOICES } ?: kumahub.words.AnkiKnown.DEFAULT_DAYS
        set(value) = prefs.edit().putInt("anki_known_days", value).apply()

    fun ankiDecks(lang: Lang): List<String> = AnkiSource.decks(prefs.getString("anki_decks_${lang.code}", null), lang)

    fun setAnkiDecks(lang: Lang, decks: List<String>) = prefs.edit().putString("anki_decks_${lang.code}", AnkiSource.encode(decks)).apply()

    fun ankiWordField(lang: Lang): String = prefs.getString("anki_word_${lang.code}", null)?.takeIf { it.isNotBlank() } ?: AnkiSource.DEFAULT_WORD

    fun setAnkiWordField(lang: Lang, field: String) = prefs.edit().putString("anki_word_${lang.code}", field).apply()

    fun ankiReadingField(lang: Lang): String = prefs.getString("anki_reading_${lang.code}", null)?.takeIf { it.isNotBlank() } ?: AnkiSource.DEFAULT_READING

    fun setAnkiReadingField(lang: Lang, field: String) = prefs.edit().putString("anki_reading_${lang.code}", field).apply()

    companion object {
        const val PAUSE_END_DEFAULT = "pause_end_default"
        const val PLAIN_WORDS = "plain_words"
        const val TORRENTS = "torrents_on"
        const val SONG_LYRICS = "song_lyrics"
    }
}

enum class Subtitles {
    HIDDEN, BOTH_HIDDEN, BLURRED, BOTH_BLURRED, TARGET, BOTH, ENGLISH;

    fun label(lang: Lang): String = when (this) {
        HIDDEN -> io.github.pedrubik2000.kumapie.i18n.tr("%s, hidden until paused", lang.displayName)
        BOTH_HIDDEN -> io.github.pedrubik2000.kumapie.i18n.tr("%1\$s + %2\$s, hidden until paused", lang.displayName, lang.translationDisplayName)
        BLURRED -> io.github.pedrubik2000.kumapie.i18n.tr("%s, blurred", lang.displayName)
        TARGET -> lang.displayName
        BOTH_BLURRED -> io.github.pedrubik2000.kumapie.i18n.tr("%1\$s + %2\$s, blurred", lang.displayName, lang.translationDisplayName)
        BOTH -> "${lang.displayName} + ${lang.translationDisplayName}"
        ENGLISH -> lang.translationDisplayName
    }

    fun next(): Subtitles = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(target: Boolean, english: Boolean): Subtitles = when {
            target && english -> BOTH
            target -> TARGET
            english -> ENGLISH
            else -> HIDDEN
        }
    }
}

const val SKIP_OFF = "off"
const val SKIP_OPENING = "opening"
const val SKIP_BOTH = "both"
