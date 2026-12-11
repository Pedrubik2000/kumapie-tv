package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DictProfiles
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.lang.activeProfile
import io.github.pedrubik2000.kumapie.lang.deleteProfile
import io.github.pedrubik2000.kumapie.lang.newProfile
import io.github.pedrubik2000.kumapie.lang.profiles
import io.github.pedrubik2000.kumapie.lang.renameProfile
import io.github.pedrubik2000.kumapie.lang.useProfile
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun DictProfilesRow(dicts: YomitanDictionaries, all: List<YomitanDictionaries.Dict>) {
    var tick by remember { mutableIntStateOf(0) }
    val stored by DictProfiles.version.collectAsState()
    val profiles = remember(all, tick, stored) { dicts.profiles() }
    val active = remember(all, tick, stored) { dicts.activeProfile() }
    var naming by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    fun label(p: DictProfiles.Profile) = if (p.id == DictProfiles.MAIN) tr("Main") else p.name
    val current = profiles.firstOrNull { it.id == active }

    CapsLabel(tr("Profile"), Modifier, Colors.dim)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        profiles.forEach { p -> LookChip(selected = p.id == active, onClick = { dicts.useProfile(p.id); tick++ }, label = { Text(label(p)) }) }
        LookChip(selected = false, onClick = { name = ""; naming = "" }, label = { Text(tr("New profile")) }, role = Role.Button)
    }
    if (current != null && current.id != DictProfiles.MAIN) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(tr("Rename"), { name = current.name; naming = current.id })
        Pill(tr("Delete"), { deleting = true })
    }
    naming?.let { id ->
        LookDialog(if (id.isEmpty()) tr("New profile") else tr("Rename"), { naming = null },
            body = { LookTextField(name, { name = it }, Modifier.fillMaxWidth(), label = tr("Name"), singleLine = true) },
            buttons = {
                Pill(tr("Cancel"), { naming = null })
                Pill(tr("Save"), {
                    if (id.isEmpty()) dicts.newProfile(name.trim()) else dicts.renameProfile(id, name.trim())
                    tick++; naming = null
                }, primary = true, enabled = name.isNotBlank())
            })
    }
    if (deleting && current != null) LookDialog(tr("Delete %s?", current.name), { deleting = false },
        body = { Text(tr("It goes away on every device. Devices using it go back to Main.")) },
        buttons = {
            Pill(tr("Cancel"), { deleting = false })
            Pill(tr("Delete"), { dicts.deleteProfile(current.id); tick++; deleting = false }, primary = true)
        })
}
