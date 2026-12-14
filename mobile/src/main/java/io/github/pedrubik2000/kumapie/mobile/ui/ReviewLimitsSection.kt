package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardFrequency
import io.github.pedrubik2000.kumapie.lang.SettingsSync
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun ReviewLimitsSection(library: Library) {
    CardsToSection(library)
    if (rememberCardsTo(library)) return
    val prefs = library.settings.prefs
    val limits = remember { SettingsSync.limits(prefs) }
    CapsLabel(tr("Cards a day"), Modifier, Colors.dim)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DayLimit(prefs, tr("New"), SettingsSync.NEW_PER_DAY, limits.newPerDay)
        DayLimit(prefs, tr("Reviews"), SettingsSync.MAX_PER_DAY, limits.maxPerDay)
    }
    Text(tr("Counted across all your devices."), fontSize = 13.sp, color = Colors.dim)
    CapsLabel(tr("New cards order"), Modifier, Colors.dim)
    val dicts by library.yomitan.all.collectAsState()
    var order by remember { mutableStateOf(CardFrequency.order(prefs)) }
    val choices = listOf(CardFrequency.FOLLOW to tr("Follow Hachidori"), "harmonic" to tr("Harmonic mean"), "average" to tr("Average rank")) +
        dicts.filter { it.enabled && it.freq > 0 }.map { "dict:${it.title}" to it.title } + listOf(CardFrequency.MINED to tr("Oldest mined first"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label) ->
            LookChip(selected = order == value, label = { Text(label) }, onClick = { order = value; prefs.edit().putString(SettingsSync.NEW_ORDER, value).apply() })
        }
    }
    Text(tr("Words without a frequency come last."), fontSize = 13.sp, color = Colors.dim)
}

@Composable
private fun DayLimit(prefs: android.content.SharedPreferences, label: String, key: String, now: Int) {
    var text by remember { mutableStateOf(now.toString()) }
    androidx.compose.runtime.DisposableEffect(prefs, key) {
        val follow = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, k -> if (k == key) p.all[key]?.toString()?.let { if (it != text) text = it } }
        prefs.registerOnSharedPreferenceChangeListener(follow)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(follow) }
    }
    Text(label, fontSize = 14.sp)
    LookTextField(text, { v -> text = v.filter(Char::isDigit).take(4); text.toIntOrNull()?.let { prefs.edit().putInt(key, it).apply() } },
        singleLine = true, modifier = Modifier.width(80.dp))
}
