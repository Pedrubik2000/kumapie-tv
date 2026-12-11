package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject

object DictJson {
    fun toJson(d: YomitanDictionaries.Dict): JSONObject = JSONObject().put("folder", d.folder).put("title", d.title).put("lang", d.lang)
        .put("revision", d.revision).put("terms", d.terms).put("freq", d.freq).put("pitch", d.pitch).put("kanji", d.kanji)
        .put("enabled", d.enabled).put("updatable", d.updatable).put("indexUrl", d.indexUrl).put("downloadUrl", d.downloadUrl)
        .put("group", d.group).apply { if (d.owner.isNotEmpty()) put("owner", d.owner).put("key", d.key) }

    fun fromJson(o: JSONObject) = YomitanDictionaries.Dict(o.getString("folder"), o.getString("title"), o.getString("lang"), o.optString("revision"),
        o.optLong("terms"), o.optLong("freq"), o.optLong("pitch"), o.optLong("kanji"), o.optBoolean("enabled", true),
        o.optBoolean("updatable"), o.optString("indexUrl").takeIf { it.isNotBlank() },
        o.optString("downloadUrl").takeIf { it.isNotBlank() }, o.optString("group"), o.optString("owner"), o.optString("key"))
}
