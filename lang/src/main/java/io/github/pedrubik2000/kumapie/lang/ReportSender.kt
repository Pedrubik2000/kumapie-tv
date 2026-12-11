package io.github.pedrubik2000.kumapie.lang

class Delivery(val issue: String)

object ReportSender {
    fun deliver(qrCap: Int, issueUrl: (Int) -> String) = Delivery(issueUrl(if (qrCap > 0) qrCap else CrashReports.ISSUE_CAP))
}
