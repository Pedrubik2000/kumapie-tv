package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.lang.DictProfiles
import io.github.pedrubik2000.kumapie.lang.activeProfile
import io.github.pedrubik2000.kumapie.lang.deleteProfile
import io.github.pedrubik2000.kumapie.lang.newProfile
import io.github.pedrubik2000.kumapie.lang.profiles
import io.github.pedrubik2000.kumapie.lang.renameProfile
import io.github.pedrubik2000.kumapie.lang.useProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun DictProfilesRow() {
    val dicts = PcDicts.yomitan
    val scope = rememberCoroutineScope()
    val all by dicts.all.collectAsState()
    val stored by DictProfiles.version.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val profiles = remember(all, tick, stored) { dicts.profiles() }
    val active = remember(all, tick, stored) { dicts.activeProfile() }
    var naming by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    val current = profiles.firstOrNull { it.id == active }
    fun act(work: () -> Unit) { scope.launch { withContext(Dispatchers.IO) { work() }; tick++ } }

    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caps(tr("Profile"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            profiles.forEach { p -> Button(if (p.id == DictProfiles.MAIN) tr("Main") else p.name, primary = p.id == active) { act { dicts.useProfile(p.id) }; deleting = false; naming = null } }
            Button(tr("New profile")) { name = ""; naming = ""; deleting = false }
        }
        if (current != null && current.id != DictProfiles.MAIN && naming == null && !deleting) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(tr("Rename")) { name = current.name; naming = current.id }
            Button(tr("Delete")) { deleting = true }
        }
        naming?.let { id ->
            Field(tr("Name"), name, { name = it })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (name.isNotBlank()) Button(tr("Save"), primary = true) {
                    val n = name.trim()
                    act { if (id.isEmpty()) dicts.newProfile(n) else dicts.renameProfile(id, n) }
                    naming = null
                }
                Button(tr("Cancel")) { naming = null }
            }
        }
        if (deleting && current != null) {
            Line(tr("Delete %s?", current.name), Look.body.copy(fontSize = 16.sp))
            Line(tr("It goes away on every device. Devices using it go back to Main."), Look.body.copy(color = Look.muted, fontSize = 12.sp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(tr("Delete"), primary = true) { act { dicts.deleteProfile(current.id) }; deleting = false }
                Button(tr("Cancel")) { deleting = false }
            }
        }
    }
}
