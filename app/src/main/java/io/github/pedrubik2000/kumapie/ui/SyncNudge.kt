package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.BuildConfig
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AloneStream
import io.github.pedrubik2000.kumapie.lang.CrashCollector
import io.github.pedrubik2000.kumapie.lang.SubReports
import io.github.pedrubik2000.kumapie.player.SceneController

@Composable
internal fun SyncNudge(ctl: SceneController, tail: @Composable () -> Unit) {
    val prefs = ctl.settings.prefs
    var kept by remember { mutableStateOf(AloneStream.kept(prefs, ctl.episode.id)) }
    fun shift(by: Double) {
        AloneStream.shift(ctl, prefs, by)
        kept = AloneStream.kept(prefs, ctl.episode.id)
    }
    OptionRow(tr("Subtitle timing"), "%+.1f s".format(java.util.Locale.ROOT, kept), {}, { shift(0.5 * it) }, note = "← −0.5 s · +0.5 s →")
    OptionsDivider()
    OptionRow(tr("Reset sync"), null, { AloneStream.reset(ctl, prefs); kept = AloneStream.kept(prefs, ctl.episode.id) })
    val context = LocalContext.current
    var reporting by remember { mutableStateOf(false) }
    OptionRow(tr("Report subtitle timing"), null, { reporting = true })
    tail()
    if (reporting) {
        val report = remember { SubReports.of(ctl, prefs) }
        val env = remember { CrashCollector.env(context, "tv", BuildConfig.VERSION_NAME) }
        TvCrashDialog({ kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            SubReports.send(report, env, io.github.pedrubik2000.kumapie.lang.CrashReports.QR_CAP) { io.github.pedrubik2000.kumapie.lang.PcReports.send(context, report, env) } } },
            {}, { reporting = false },
            question = tr("Report the subtitle timing of this episode to your PC?"),
            detail = tr("Sends the title, episode, video source, subtitle file, how they were fitted, the lines on screen and your last plays, nothing else."))
    }
}
