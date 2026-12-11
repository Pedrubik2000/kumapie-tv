package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object LookupWarm {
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
