package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.player.SceneController
import java.net.URLEncoder

data class ReportCue(val start: Double, val end: Double, val text: String)

data class SubReport(
    val title: String, val titleId: String, val anilist: Int?, val episode: Int?, val source: String, val videoFile: String,
    val shift: Double, val nudge: Double, val savedKey: String, val position: Double,
    val now: ReportCue?, val next: List<ReportCue>, val media: String, val play: Play? = null,
)

object SubReports {
    private const val TEXT_MAX = 120
    private const val PLAY_MIN = 60

    private fun clean(s: String) = CrashReports.scrub(s).take(TEXT_MAX)

    private val extension = Regex(""".+[.][A-Za-z0-9]{2,5}""")

    fun fileName(s: String): String = clean(s.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').substringAfterLast('\\'))

    fun mediaName(url: String): String = fileName(url).takeIf { extension.matches(it) }.orEmpty()

    fun cues(ctl: SceneController, at: Double, n: Int = 2): Pair<ReportCue?, List<ReportCue>> {
        val all = ctl.scenes.flatMap { it.cues }.sortedBy { it.start }.map { ReportCue(it.start, it.end, clean(it.text)) }
        val i = all.indexOfLast { it.start <= at }
        return all.getOrNull(i) to all.drop(i + 1).take(n)
    }

    fun anilistOf(prefs: SharedPreferences, episodeId: String): Int? {
        val titleId = io.github.pedrubik2000.kumapie.data.Addons.titleOf(io.github.pedrubik2000.kumapie.data.StreamedEpisode.addonId(episodeId))
        return prefs.getString("anilist_of_kitsu_" + titleId.removePrefix("kitsu:").substringBefore(':'), null)?.toIntOrNull()
    }

    fun of(ctl: SceneController, prefs: SharedPreferences, shift: Double? = null, play: Play? = Plays.now()): SubReport {
        val id = ctl.episode.id
        val file = prefs.getString(FitKeys.fileKey(id), "").orEmpty()
        val key = FitKeys.offKey(id, file)
        val titleId = io.github.pedrubik2000.kumapie.data.Addons.titleOf(io.github.pedrubik2000.kumapie.data.StreamedEpisode.addonId(id))
        val (now, next) = cues(ctl, ctl.position)
        return SubReport(clean(ctl.episode.show), clean(titleId),
            anilistOf(prefs, id),
            FitKeys.episodeNumber(id), if (io.github.pedrubik2000.kumapie.data.StreamedEpisode.isOne(id)) "jimaku" else "pc", fileName(file),
            shift ?: prefs.getFloat(key, 0f).toDouble(), FitKeys.nudge(prefs, id), clean(key),
            ctl.position, now, next, mediaName(ctl.episode.video), play)
    }

    fun json(r: SubReport, e: CrashEnv, plays: org.json.JSONArray, at: Long = System.currentTimeMillis()): org.json.JSONObject {
        fun c(x: ReportCue) = org.json.JSONObject().put("start", x.start).put("end", x.end).put("text", x.text)
        return org.json.JSONObject().put("kind", "timing").put("at", at).put("app", e.app).put("version", e.version).put("model", e.model)
            .put("title", r.title).put("titleId", r.titleId).put("anilist", r.anilist ?: org.json.JSONObject.NULL).put("episode", r.episode ?: org.json.JSONObject.NULL)
            .put("source", r.source).put("videoFile", r.videoFile).put("video", r.media).put("key", r.savedKey)
            .put("shift", r.shift).put("nudge", r.nudge).put("position", r.position)
            .put("now", r.now?.let(::c) ?: org.json.JSONObject.NULL).put("next", org.json.JSONArray(r.next.map(::c)))
            .put("play", r.play?.json() ?: org.json.JSONObject.NULL).put("plays", plays)
    }


    fun name(r: SubReport) = r.title + " ep " + (r.episode ?: "?")

    private fun f(x: Double) = "%.2f".format(java.util.Locale.ROOT, x)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun issueUrl(r: SubReport, e: CrashEnv, cap: Int = CrashReports.ISSUE_CAP): String {
        fun c(x: ReportCue) = "${f(x.start)}-${f(x.end)} ${x.text.take(40)}"
        fun url(cues: Boolean, n: Int, extra: Boolean): String {
            val body = "kumapie ${e.version} (${e.app}), ${e.model}\n\n- Source: ${r.source} ${r.videoFile.take(n)}\n" +
                (if (extra) "- Video: ${r.media.take(n)}\n- Key: ${r.savedKey.take(n)}\n" else "") +
                (if (n > 0) r.play?.lines()?.joinToString("") { "- ${it.take(maxOf(n, PLAY_MIN))}\n" }.orEmpty() else "") +
                "- Shift: ${f(r.shift)} s, nudge: ${f(r.nudge)} s\n- Position: ${f(r.position)} s\n" +
                (if (cues) "- Now: ${r.now?.let(::c)}\n" + r.next.joinToString("") { "- Next: ${c(it)}\n" } else "")
            return "${CrashReports.ISSUES}?title=${enc("Subtitle timing: " + r.title.take(n) + " ep " + (r.episode ?: "?"))}&body=${enc(body)}"
        }
        val tries = listOf(Triple(true, 120, true), Triple(false, 120, true), Triple(false, 30, false), Triple(false, 12, false), Triple(false, 0, false))
        return tries.firstNotNullOfOrNull { (cues, n, extra) -> url(cues, n, extra).takeIf { it.length <= cap } } ?: url(false, 0, false)
    }

    fun send(r: SubReport, e: CrashEnv, qrCap: Int = 0, toPc: () -> String? = { null }): Delivery =
        ReportSender.deliver(qrCap, toPc) { cap -> issueUrl(r, e, cap) }
}
