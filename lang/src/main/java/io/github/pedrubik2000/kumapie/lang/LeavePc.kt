package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Api
import org.json.JSONObject

object LeavePc {
    class Result(val cards: Map<String, Int>, val marks: Int) {
        override fun toString() = "$cards cards, $marks marks"
    }

    suspend fun run(context: Context, pc: Api, server: String, person: String, languages: List<Language>, addons: Addons): Result {
        val cards = Cards.get(context).srs.takeFromPc(server, person, languages)
        val progress = Progress.of(context)
        progress.sync(pc)
        val marked = progress.merged.marked
        languages.forEach { l -> l.known.useMarked(marked.mapNotNull(l::wordOfMark).toSet()) }
        PersonalDictionary.get(context).sync(pc::personalDictionary)
        addons.keepFromPc(pc.saved(), pc.going())
        return Result(cards, marked.size).also { android.util.Log.i("kumapie", "left the PC: $it") }
    }

    fun newestMarks(parts: List<JSONObject>): Set<String> {
        val latest = HashMap<String, Pair<Boolean, Long>>()
        for (p in parts) p.optJSONObject("marked")?.let { m ->
            for (k in m.keys()) {
                val a = m.optJSONArray(k) ?: continue
                if ((latest[k]?.second ?: -1) <= a.optLong(1)) latest[k] = a.getBoolean(0) to a.optLong(1)
            }
        }
        return latest.filterValues { it.first }.keys
    }
}
