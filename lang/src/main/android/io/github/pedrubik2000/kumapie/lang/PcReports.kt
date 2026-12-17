package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONObject
import java.io.File

object PcReports {
    fun ready(context: Context) {
        val app = context.applicationContext
        if (Plays.dir == null) Plays.dir = File(app.filesDir, "plays")
        if (Plays.sink == null) Plays.sink = { played(app, it) }
    }

    private fun outbox(context: Context) = HubReports.Outbox(File(context.filesDir, "reports-out"))

    private fun sender(context: Context): ((JSONObject) -> Result<Unit>)? {
        val p = DeviceSync.with(Settings(context)) ?: return null
        val me = Progress.of(context).device
        return { o -> HubReports.send(DeviceSync.withPort(p.address), me, p.secret, o) }
    }

    fun send(context: Context, r: SubReport, e: CrashEnv): String? {
        ready(context)
        val go = sender(context) ?: return null
        val o = SubReports.json(r, e, Plays.all())
        outbox(context).flush(go)
        if (go(o).isSuccess) return tr("Report sent to the PC")
        outbox(context).put(o)
        return tr("The PC is off: the report goes to it when it is on.")
    }

    fun played(context: Context, play: Play) {
        ready(context)
        Plays.add(play)
        val app = context.applicationContext
        kotlin.concurrent.thread(isDaemon = true, name = "plays") {
            val go = sender(app) ?: return@thread
            outbox(app).flush(go)
            go(HubReports.plays(Progress.of(app).device, Plays.all()))
        }
    }
}
