package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings

internal val NO_NAV = RailNav({}, {}, {}, {}, {}, {})

internal fun testApi(s: Settings) = Addons(s.addons, s.prefs)

internal class ShowsFake(private val body: () -> String) : io.github.pedrubik2000.kumapie.data.Discovery {
    fun shows(): List<io.github.pedrubik2000.kumapie.data.Show> = org.json.JSONObject(body()).getJSONArray("shows").let { a ->
        (0 until a.length()).map { i -> a.getJSONObject(i) }.map { s ->
            val eps = s.getJSONArray("episodes")
            io.github.pedrubik2000.kumapie.data.Show(s.getString("id"), s.getString("title"), s.optString("kind"), s.getString("poster"),
                (0 until eps.length()).map { j -> eps.getJSONObject(j) }.map { e ->
                    io.github.pedrubik2000.kumapie.data.Episode(e.getString("id"), e.getString("title"), e.optInt("season"), e.optInt("episode"),
                        e.optDouble("duration"), e.getString("thumb"), e.optInt("scenes"), e.optInt("seen"), e.optInt("easy"),
                        if (e.isNull("resume")) null else e.getDouble("resume"), resumedAt = e.optLong("resumed_at"))
                }, s.optString("lang", "ja"))
        }
    }

    override suspend fun going() = io.github.pedrubik2000.kumapie.data.continueRow(shows())
    override suspend fun board() = emptyList<Pair<String, List<io.github.pedrubik2000.kumapie.data.Found>>>()
    override suspend fun discover(q: String) = emptyList<io.github.pedrubik2000.kumapie.data.Found>()
    override suspend fun discoverMeta(type: String, id: String) = org.json.JSONObject()
    override suspend fun discoverStreams(type: String, id: String) = org.json.JSONArray()
    override suspend fun saved() = emptyList<io.github.pedrubik2000.kumapie.data.Found>()
    override suspend fun save(title: io.github.pedrubik2000.kumapie.data.Found, on: Boolean) = emptyList<io.github.pedrubik2000.kumapie.data.Found>()
    override suspend fun seen(id: String, on: Boolean) {}
}
