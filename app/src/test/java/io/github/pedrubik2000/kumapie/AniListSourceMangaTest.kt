package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.AniList
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListSourceMangaTest {
    private fun edge(type: String, rel: String, id: Long, format: String = "MANGA") =
        JSONObject().put("relationType", rel).put("node", JSONObject().put("id", id).put("type", type).put("format", format))

    @Test fun mangaSource() = assertEquals(30L, AniList.sourceMangaOf(JSONArray()
        .put(edge("ANIME", "SEQUEL", 10, "TV")).put(edge("MANGA", "ADAPTATION", 20)).put(edge("MANGA", "SOURCE", 30))))

    @Test fun novelSource() = assertEquals(40L, AniList.sourceMangaOf(JSONArray().put(edge("ANIME", "PREQUEL", 10, "TV")).put(edge("MANGA", "SOURCE", 40, "NOVEL"))))

    @Test fun luckyStarMangaIsAnAdaptation() = assertEquals(30587L, AniList.sourceMangaOf(JSONArray()
        .put(edge("MANGA", "ADAPTATION", 30587)).put(edge("ANIME", "SIDE_STORY", 4472, "OVA"))))

    @Test fun originalAnimeHasNone() = assertNull(AniList.sourceMangaOf(JSONArray().put(edge("ANIME", "SEQUEL", 10, "TV")).put(edge("ANIME", "SOURCE", 11, "TV"))))
}
