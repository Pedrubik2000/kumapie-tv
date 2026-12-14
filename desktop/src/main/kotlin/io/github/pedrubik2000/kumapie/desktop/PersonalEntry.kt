package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.PersonalDictionary
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object PersonalEdit {
    fun entry(text: String, target: String, reading: String, meaning: String): PersonalDictionary.Entry? {
        val word = text.trim()
        val same = target.trim()
        if (word.isEmpty() || same == word || (same.isEmpty() && meaning.isBlank())) return null
        return PersonalDictionary.Entry(Lang.JAPANESE.code, word, same, if (same.isEmpty()) reading.trim() else "", if (same.isEmpty()) meaning.trim() else "")
    }

    fun save(old: PersonalDictionary.Entry?, e: PersonalDictionary.Entry) = PcDicts.yomitan.personal.let { p ->
        if (old != null && old.text != e.text) p.delete(old)
        p.save(e)
    }
}

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Caps(label)
    BasicTextField(value, onChange, Modifier.fillMaxWidth().background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
        textStyle = Look.body.copy(fontSize = 15.sp), singleLine = true, cursorBrush = SolidColor(Look.accent))
}

@Composable
internal fun PersonalEditor(word: String, onDone: (changed: Boolean) -> Unit) {
    val personal = PcDicts.yomitan.personal
    val old = remember { personal.entry(Lang.JAPANESE.code, word) }
    var text by remember { mutableStateOf(old?.text ?: word) }
    var target by remember { mutableStateOf(old?.target.orEmpty()) }
    var reading by remember { mutableStateOf(old?.reading.orEmpty()) }
    var meaning by remember { mutableStateOf(old?.meaning.orEmpty()) }
    val same = target.trim()
    val found by produceState<String?>(null, same) {
        value = if (same.isEmpty()) null else withContext(Dispatchers.IO) {
            PcDicts.yomitan.query(Lang.JAPANESE, same).firstOrNull()?.let { t ->
                t.expression + (t.reading.takeIf { it.isNotBlank() && it != t.expression }?.let { " [$it]" } ?: "") +
                    (t.glossaries.firstOrNull()?.senses?.firstOrNull()?.let { ": $it" } ?: "")
            } ?: tr("Not in your dictionaries.")
        }
    }
    val entry = PersonalEdit.entry(text, target, reading, meaning)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().background(Color.Black).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Line(tr("My meaning"), Look.mincho(20.sp))
            Field(tr("Word, as written"), text, { text = it })
            Field(tr("Same as (an existing word)"), target, { target = it })
            found?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), maxLines = 2) }
            if (same.isEmpty()) {
                Field(tr("Reading"), reading, { reading = it })
                Field(tr("Meaning"), meaning, { meaning = it })
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry != null) Button(tr("Save"), primary = true) { PersonalEdit.save(old, entry); onDone(true) }
                if (old != null) Button(tr("Delete")) { personal.delete(old); onDone(true) }
                Button(tr("Cancel")) { onDone(false) }
            }
        }
    }
}
