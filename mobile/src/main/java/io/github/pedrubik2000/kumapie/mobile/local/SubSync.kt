package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.util.Locale

class SubSync(private val context: Context) {
    private val parakeet = Parakeet(context)
    private val vad: File get() = File(parakeet.dir, "silero_vad.onnx").takeIf { it.exists() }
        ?: File(context.getExternalFilesDir(null) ?: context.filesDir, "models/silero_vad.onnx")

    var reference: List<Pair<Double, Double>> = emptyList()
        private set
    var speech = false
        private set

    suspend fun sync(audio: File, subs: File, out: File, reference: JSONArray? = null): String = withContext(Dispatchers.IO) {
        if (reference != null && reference.length() > 0) {
            this@SubSync.reference = (0 until reference.length()).map { i -> reference.getJSONArray(i).let { it.getDouble(0) to it.getDouble(1) } }
            speech = false
            val ref = File(context.cacheDir, "sync-reference.srt")
            ref.writeText((0 until reference.length()).joinToString("\n") { i ->
                val c = reference.getJSONArray(i)
                "${i + 1}\n${ts(c.getDouble(0))} --> ${ts(c.getDouble(1))}\n.\n"
            })
            try {
                val log = alass(ref, subs, out, "--split-penalty", "11")
                return@withContext (if (!strayPart(log)) summary(log) else summary(alass(ref, subs, out, "--no-split"))) +
                    tr(" (to the video's English subtitles)")
            } finally {
                ref.delete()
            }
        }
        val model = vad
        if (!model.exists()) {
            model.parentFile!!.mkdirs()
            val part = File(model.path + ".part")
            URL(Parakeet.FILES.first { it.first == "silero_vad.onnx" }.second).openStream().use { i -> part.outputStream().use { i.copyTo(it) } }
            part.renameTo(model)
        }
        val spans = ArrayList<String>()
        val heard = ArrayList<Pair<Double, Double>>()
        parakeet.speech(audio, model) { start, pcm, _ ->
            heard += start / 16000.0 to (start + pcm.size) / 16000.0
            spans += "${spans.size + 1}\n${ts(start / 16000.0)} --> ${ts((start + pcm.size) / 16000.0)}\n.\n"
        }
        this@SubSync.reference = heard
        speech = true
        val ref = File(context.cacheDir, "sync-reference.srt")
        ref.writeText(spans.joinToString("\n"))
        try {
            val log = alass(ref, subs, out, "--split-penalty", "11")
            if (!strayPart(log)) summary(log) else summary(alass(ref, subs, out, "--no-split")) + tr(" (one offset: parts looked like songs)")
        } finally {
            ref.delete()
        }
    }

    private suspend fun alass(ref: File, subs: File, out: File, vararg options: String): String {
        val bin = File(context.applicationInfo.nativeLibraryDir, "libalass.so")
        val proc = ProcessBuilder(listOf(bin.path, *options, ref.path, subs.path, out.path)).redirectErrorStream(true).start()
        try {
            val log = runInterruptible { proc.inputStream.bufferedReader().readText() }
            val code = runInterruptible { proc.waitFor() }
            if (code != 0 || !out.exists()) error("alass exited with $code: " + log.lines().lastOrNull { it.isNotBlank() })
            return log
        } finally {
            proc.destroy()
        }
    }

    companion object {
        private fun ts(t: Double): String {
            val ms = Math.round(t * 1000)
            return "%02d:%02d:%02d,%03d".format(Locale.ROOT, ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)
        }

        private fun shifts(log: String) = Regex("""shifted block of (\d+) subtitles .*? by (-?)(\d+):(\d+):(\d+\.\d+)""").findAll(log).map { m ->
            val (count, sign, h, min, s) = m.destructured
            count.toInt() to (if (sign == "-") -1 else 1) * (h.toInt() * 3600 + min.toInt() * 60 + s.toDouble())
        }.toList()

        fun strayPart(log: String): Boolean {
            val parts = shifts(log)
            val main = parts.maxByOrNull { it.first }?.second ?: return false
            return parts.any { it.first >= 5 && kotlin.math.abs(it.second - main) > 20 }
        }

        fun summary(log: String): String {
            val shifts = shifts(log)
            val ratio = Regex("""ratio is ([\d.]+/[\d.]+)""").find(log)?.groupValues?.get(1)?.takeIf { it != "1" }
            fun s(x: Double) = "%+.2f s".format(Locale.ROOT, x)
            val main = shifts.maxByOrNull { it.first }?.second ?: 0.0
            val parts = shifts.count { it.first >= 5 }
            return (if (parts > 1) tr("%1\$d parts, mostly %2\$s", parts, s(main)) else s(main)) + (ratio?.let { tr(", frame rate %s", it) } ?: "")
        }
    }
}
