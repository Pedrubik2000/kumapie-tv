package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.keys
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.Action
import io.github.pedrubik2000.kumapie.player.Binding
import io.github.pedrubik2000.kumapie.player.KeyContext
import io.github.pedrubik2000.kumapie.player.text

private class HelpItem(val text: String, val keys: Set<Binding>)

private fun helpItems(settings: Settings, lang: Lang, context: KeyContext): List<HelpItem> {
    val keys = settings.keys(context)
    val items = Action.entries.filter { it.context == context }.flatMap { action ->
        val bound = keys.filterValues { it == action }.keys
        val more = if (action == Action.PICK_DOWN) listOf(HelpItem(tr("More meanings (word card)"), bound.filter { !it.long }.toSet())) else emptyList()
        listOf(HelpItem(action.text(lang), bound)) + more
    }
    val back = if (context == KeyContext.PICKER) listOf(HelpItem(tr("Back: close the picker"), emptySet())) else emptyList()
    return items.filter { it.keys.isNotEmpty() } + back
}

/** Every action that has a button, as set now (Settings > Change buttons), named for the episode's [lang]. Any button closes it. */
@Composable
fun HelpOverlay(settings: Settings, lang: Lang) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f))) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Arcade.accent))
            Column(Modifier.padding(start = 40.dp, end = 40.dp, top = 14.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Buttons"), color = Colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    KeyContext.entries.forEach { context ->
                        Column(Modifier.weight(1f).background(block(if (context == KeyContext.WATCH) 6 else 0)).padding(vertical = 4.dp)) {
                            Caps(context.text, Modifier.padding(horizontal = 12.dp, vertical = 3.dp), color = Colors.dim, fontSize = 11.sp, mono = true)
                            helpItems(settings, lang, context).forEach { HelpRow(it) }
                        }
                    }
                }
                Text(tr("Speed, pause after each line, subtitles and this list: Options (hold ↓, or Menu).") + "   " +
                    tr("Change the buttons in Settings > Change buttons.   Any button closes this."),
                    fontSize = 12.sp, color = Colors.dim, fontFamily = LookFonts.ui)
            }
        }
    }
}

@Composable
private fun HelpRow(item: HelpItem) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(end = 12.dp).widthIn(min = 158.dp)) { if (item.keys.isNotEmpty()) KeyHints(item.keys) else KeyCap(tr("Back")) }
        Text(item.text, fontSize = 13.sp, lineHeight = 17.sp, color = Colors.text, fontFamily = LookFonts.ui, modifier = Modifier.weight(1f))
    }
}
