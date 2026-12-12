package io.github.pedrubik2000.kumapie.lang

data class WordFacts(val best: Double?, val reviewed: Boolean, val manual: Boolean) {
    companion object {
        const val KNOWN_MANUALLY = "_card-status::i+0-manually"

        fun hasTag(tags: Collection<String>, tag: String) = tags.any { it.equals(tag, true) || it.startsWith("$tag::", true) }

        fun of(morphs: Map<Long, Set<String>>, manualNotes: Set<Long>, reviewed: List<Pair<Long, Double?>>): Map<String, WordFacts> {
            val words = HashMap<String, WordFacts>()
            for (nid in morphs.keys) for (w in morphs[nid]!!) words[w] = words[w] ?: WordFacts(null, false, false)
            for (nid in manualNotes) morphs[nid]?.forEach { w -> words[w] = words[w]!!.copy(manual = true) }
            for ((nid, stability) in reviewed) morphs[nid]?.forEach { w ->
                val f = words[w]!!
                words[w] = f.copy(best = listOfNotNull(f.best, stability).maxOrNull(), reviewed = true)
            }
            return words
        }

        fun japaneseKeys(model: JapaneseModel, texts: List<String>): List<Set<String>> {
            val words = if (model.splitterReady) model.words(texts) else null
            return model.parse(texts).mapIndexed { i, tokens ->
                (tokens + words?.get(i).orEmpty()).filter { it.isWord }.map { it.base }.toSet()
            }
        }
    }
}
