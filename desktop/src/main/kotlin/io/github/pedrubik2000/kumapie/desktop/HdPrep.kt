package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import java.io.File
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger

object HdPrep {
    private const val JCEFMAVEN = "me.friwi.jcefmaven"
    private val line = Regex("""^\s*([A-Z_]+)\s*\|>\s*(.*)$""")
    private val keep = mutableListOf<Logger>()

    var stage by mutableStateOf<String?>(null)
        private set
    var percent by mutableStateOf<Float?>(null)
        private set

    fun parse(message: String?): Pair<String, Float?>? {
        val m = line.find(message ?: return null) ?: return null
        return m.groupValues[1] to m.groupValues[2].trim().toFloatOrNull()?.coerceIn(0f, 100f)
    }

    fun watch(jcefDir: File) {
        if (File(jcefDir, "install.lock").isFile) return
        stage = "LOCATING"
        val logger = Logger.getLogger(JCEFMAVEN).also { keep += it }
        logger.addHandler(object : Handler() {
            override fun publish(r: LogRecord) {
                val (s, p) = parse(r.message) ?: return
                if (s == "INITIALIZED") return done()
                if (stage != null) { stage = s; percent = p }
            }
            override fun flush() {}
            override fun close() {}
        })
    }

    fun done() { stage = null; percent = null }

    val covering: Boolean get() = stage != null && !Hd.ready && Hd.problem == null

    fun label(stage: String): String = when (stage) {
        "LOCATING", "DOWNLOADING" -> tr("Downloading the word popup (about 100 MB, first start only)")
        "EXTRACTING", "INSTALL" -> tr("Unpacking the word popup")
        else -> tr("Starting the word popup: Windows checks the new files once, this can take a minute")
    }
}

@Composable
fun HdPrepCover() {
    val stage = HdPrep.stage ?: return
    if (!HdPrep.covering) return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
    }, contentAlignment = Alignment.Center) {
        Column(Modifier.width(680.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Caps(tr("Getting ready"), color = Look.accent)
            Line(HdPrep.label(stage), Look.body.copy(fontSize = 20.sp), maxLines = 3)
            val p = HdPrep.percent?.takeIf { stage == "DOWNLOADING" }
            Box(Modifier.fillMaxWidth().height(3.dp).background(Look.ink.copy(alpha = 0.12f))) {
                if (p != null) Box(Modifier.fillMaxWidth(p / 100f).height(3.dp).background(Look.accent))
            }
            Line(if (p != null) "%.0f %%".format(p) else tr("Please wait"), Look.mono)
        }
    }
}
