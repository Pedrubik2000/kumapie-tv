package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CrashEnv
import io.github.pedrubik2000.kumapie.lang.HubReports
import io.github.pedrubik2000.kumapie.lang.Play
import io.github.pedrubik2000.kumapie.lang.Plays
import io.github.pedrubik2000.kumapie.lang.SubReport
import io.github.pedrubik2000.kumapie.lang.SubReports
import kumahub.srs.PeerSync
import org.json.JSONObject
import java.io.File

object PcPlays {
    val reports: File get() = File(android.content.Context.dataDir, "reports")
    private val outbox get() = HubReports.Outbox(File(android.content.Context.dataDir, "reports-out"))
    private val me get() = PcSync.peer.deviceName()

    fun ready() {
        if (Plays.dir == null) Plays.dir = File(android.content.Context.dataDir, "plays")
        if (Plays.sink == null) Plays.sink = ::played
    }

    private fun sender(): ((JSONObject) -> Result<Unit>)? {
        if (PcHub.on || !PcSync.peer.paired()) return null
        val secret = PcSync.prefsForHub.get(PeerSync.SECRET) ?: return null
        return { o -> HubReports.send(PcSync.peer.hub(), me, secret, o) }
    }

    fun played(p: Play) {
        Plays.add(p)
        kotlin.concurrent.thread(isDaemon = true, name = "plays") {
            runCatching {
                val all = HubReports.plays(me, Plays.all())
                if (PcHub.on) HubReports.save(reports, me, all)
                else sender()?.let { go -> outbox.flush(go); go(all) }
            }
        }
    }

    fun report(r: SubReport, e: CrashEnv): String? {
        ready()
        val o = SubReports.json(r, e, Plays.all())
        if (PcHub.on) return tr("Report saved in %s", HubReports.save(reports, me, o).parent)
        val go = sender() ?: return null
        outbox.flush(go)
        if (go(o).isSuccess) return tr("Report sent to the PC")
        outbox.put(o)
        return tr("The PC is off: the report goes to it when it is on.")
    }
}
