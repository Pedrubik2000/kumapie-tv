package io.github.pedrubik2000.kumapie.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Everything the app remembers on the device itself. Progress (resume, scenes seen, minutes) lives on the server. */
class Settings(context: Context) {
    /** Public so each app can keep its own settings in the same file (the TV keeps its button map here). */
    val prefs = context.getSharedPreferences("kumapie", Context.MODE_PRIVATE)

    init {
        io.github.pedrubik2000.kumapie.i18n.Tr.use(menuLanguage)
        Lang.speaker = speaks
    }

    var accent: String
        get() = prefs.getString("accent", "orange").orEmpty()
        set(value) = prefs.edit().putString("accent", value).apply()

    /** Whose device this is ("pedro", "giovanna", "jackson"; "" = no sync): its episodes go to that person's PC library. */
    var owner: String
        get() = prefs.getString("owner", "") ?: ""
        set(value) = prefs.edit().putString("owner", value).apply()

    /** The language the person speaks ("en" / "es"): translation lines and meanings. Unset: the phone's language. */
    var speaks: String
        get() = prefs.getString("speaks", null)
            ?: if (java.util.Locale.getDefault().language == "es") "es" else "en"
        set(value) { prefs.edit().putString("speaks", value).apply(); Lang.speaker = value }

    /** The menus' language: "" = the phone's, "en" or "es" (Settings > Menu language; the app restarts its screen). */
    var menuLanguage: String
        get() = prefs.getString("ui_lang", "") ?: ""
        set(value) { prefs.edit().putString("ui_lang", value).apply(); io.github.pedrubik2000.kumapie.i18n.Tr.use(value) }

    /** The dojo server, e.g. https://<pc>.<tailnet>.ts.net:8445 (no trailing slash). Empty = not set up yet. */
    var server: String
        get() = prefs.getString("server", "") ?: ""
        set(value) = prefs.edit().putString("server", normalizeServer(value)).apply()

    /** Without a PC: the user's Stremio addons, their addresses as pasted ([Addons]). kumapie ships with none. */
    var addons: List<String>
        get() = prefs.getString("addons", "").orEmpty().lines().filter { it.isNotBlank() }
        set(value) = prefs.edit().putString("addons", value.joinToString("\n")).apply()

    /** The Jimaku API key (jimaku.cc > Account) for Japanese subtitles, typed by the user, kept only here. */
    var jimakuKey: String
        get() = prefs.getString("jimaku_key", "").orEmpty()
        set(value) = prefs.edit().putString("jimaku_key", value.trim()).apply()

    /** The Real-Debrid API token (real-debrid.com/apitoken), typed by the user, kept only here. */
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

    /** The AniList username whose lists head Discover ("" none). */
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

    /**
     * The setup's "What to watch" (TV setup page, phone onboarding): [addons] with [Addons.sources]' rule, and a new
     * Real-Debrid token kept.
     */
    fun setSources(kitsu: Boolean, english: Boolean, rd: String) {
        if (rd.isNotBlank()) rdToken = rd
        addons = Addons.sources(addons, kitsu, english, rd, torrents)
    }

    /** Pause when a scene ends (true) or play on into the next one. */
    /** Primed Listening: each new scene waits on its start, its lines on screen, until play (read first, then hear). */
    var pauseAtSceneStart: Boolean
        get() = prefs.getBoolean("pause_at_scene_start", false)
        set(value) = prefs.edit().putBoolean("pause_at_scene_start", value).apply()

    var pauseAtSceneEnd: Boolean
        get() = prefs.getBoolean("pause_at_scene_end", true)
        set(value) = prefs.edit().putBoolean("pause_at_scene_end", value).apply()

    /** i+0 scenes play through: no pause at their start or end. */
    var playThroughKnown: Boolean
        get() = prefs.getBoolean("play_through_known", false)
        set(value) = prefs.edit().putBoolean("play_through_known", value).apply()

    /**
     * The app-wide word colours switch (Settings "Word colours", the players' toggles, the `.words` provider's `settings` row):
     * true = every word in the lines and definitions is plain white (no red, green or blue; words can still be picked) and
     * the work that only serves colours (reading Anki's cards) is skipped.
     */
    var plainWords: Boolean
        get() = prefs.getBoolean("plain_words", false)
        set(value) = prefs.edit().putBoolean("plain_words", value).apply()

    var songLyrics: Boolean
        get() = prefs.getBoolean(SONG_LYRICS, true)
        set(value) = prefs.edit().putBoolean(SONG_LYRICS, value).apply()

    /** Play at 0.75x. */
    var slow: Boolean
        get() = prefs.getBoolean("slow", false)
        set(value) = prefs.edit().putBoolean("slow", value).apply()

    /** The player's back / forward buttons: seconds per tap (5, 10 or 30). */
    var seekStep: Int
        get() = prefs.getInt("seek_step", 10)
        set(value) = prefs.edit().putInt("seek_step", value).apply()

    /** What the subtitles show; kept from scene to scene and between episodes. A new install starts with both lines (user, 2026-10-11). */
    var subtitles: Subtitles
        get() = runCatching { Subtitles.valueOf(prefs.getString("subtitles", null)!!.replace("GERMAN", "TARGET")) }.getOrDefault(Subtitles.BOTH)
        set(value) = prefs.edit().putString("subtitles", value.name).apply()

    /** Phone/tablet: play episodes upright, one scene per page (swipe left), instead of landscape. */
    var upright: Boolean
        get() = prefs.getBoolean("upright_player", false)
        set(value) = prefs.edit().putBoolean("upright_player", value).apply()

    /** The feed's scene levels: 0 = i+0, 1 = i+1, 2 = i+2 and up. */
    /** Episode pictures stay blurred until the episode is watched (they can give the story away). */
    var blurUnwatched: Boolean
        get() = prefs.getBoolean("blur_unwatched", true)
        set(value) = prefs.edit().putBoolean("blur_unwatched", value).apply()

    var seriesCharacters: Boolean
        get() = prefs.getBoolean("series_characters", true)
        set(value) = prefs.edit().putBoolean("series_characters", value).apply()

    /** The help screen when an episode opens, and the key hints at the top. Options > Help works either way. */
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

    var frequencyStyle: String
        get() = prefs.getString("frequency_style", "bar")?.takeIf { it == "lists" } ?: "bar"
        set(value) = prefs.edit().putString("frequency_style", value).apply()

    var ankiSource: String
        get() = prefs.getString("anki_source", AnkiSource.NONE)?.takeIf { it in AnkiSource.CHOICES } ?: AnkiSource.NONE
        set(value) = prefs.edit().putString("anki_source", value).apply()

    fun ankiDecks(lang: Lang): List<String> = AnkiSource.decks(prefs.getString("anki_decks_${lang.code}", null), lang)

    fun setAnkiDecks(lang: Lang, decks: List<String>) = prefs.edit().putString("anki_decks_${lang.code}", AnkiSource.encode(decks)).apply()

    fun ankiWordField(lang: Lang): String = prefs.getString("anki_word_${lang.code}", null)?.takeIf { it.isNotBlank() } ?: AnkiSource.DEFAULT_WORD

    fun setAnkiWordField(lang: Lang, field: String) = prefs.edit().putString("anki_word_${lang.code}", field).apply()

    fun ankiReadingField(lang: Lang): String = prefs.getString("anki_reading_${lang.code}", null)?.takeIf { it.isNotBlank() } ?: AnkiSource.DEFAULT_READING

    fun setAnkiReadingField(lang: Lang, field: String) = prefs.edit().putString("anki_reading_${lang.code}", field).apply()

    companion object {
        const val TORRENTS = "torrents_on"
        const val SONG_LYRICS = "song_lyrics"
        fun normalizeServer(value: String): String {
            val v = value.trim().trimEnd('/')
            return if (v.isEmpty() || v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
        }
    }
}

/** What the subtitles show: the episode's language (target), its translation (English), both, or nothing. */
enum class Subtitles {
    // HIDDEN / BOTH_HIDDEN: nothing while it plays, the lines once it is paused (Pedro, 2026-11-18).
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
