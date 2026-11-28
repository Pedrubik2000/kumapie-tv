package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The first word looked up in an episode paid for everything a lookup needs once: the dictionaries opened, the
 * splitter's forms, the first pages read (3 to 7 s until the definition showed on the bedroom TV, where the
 * dictionaries are read on demand, 2026-11-28). The episode's first word is looked up here, while the waiting screen
 * still shows, so the first one the viewer asks for is not the first. The voice too: its engine was bound at the
 * first word heard, 1.6 s before it could speak (same TV).
 */
internal object LookupWarm {
    /** Looks [ep]'s first word up as the word card does; answers the milliseconds it took (0: no word, not Japanese). */
    suspend fun run(languages: Languages, ep: EpisodeDetail): Long {
        if (languages.of(ep.lang) !is Japanese) return 0
        val cue = ep.scenes.asSequence().flatMap { it.cues }.firstOrNull { c -> c.segments.any { it.word != null } } ?: return 0
        val i = cue.segments.indexOfFirst { it.word != null }
        val segment = cue.segments[i]
        val t = android.os.SystemClock.elapsedRealtime()
        runCatching { languages.japanese.voice }.onFailure { android.util.Log.w("kumapie", "voice warm failed: $it") }
        withContext(Dispatchers.IO) {
            runCatching { WordCard.japaneseHeadwords(languages.japanese, cue.text, cue.segments.take(i).sumOf { it.text.length }, segment.text, segment.word ?: segment.text, "") }
                .onFailure { android.util.Log.w("kumapie", "lookup warm failed: $it") }
        }
        return android.os.SystemClock.elapsedRealtime() - t
    }
}
