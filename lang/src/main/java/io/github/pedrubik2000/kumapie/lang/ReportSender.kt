package io.github.pedrubik2000.kumapie.lang

class Delivery(val issue: String, val said: String? = null)

object ReportSender {
    fun deliver(qrCap: Int, toPc: () -> String? = { null }, issueUrl: (Int) -> String): Delivery =
        toPc()?.let { Delivery("", it) } ?: Delivery(issueUrl(if (qrCap > 0) qrCap else CrashReports.ISSUE_CAP))
}
