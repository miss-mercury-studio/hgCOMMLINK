package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable

import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

/** Tradition and spells of a character with magic. */
@Composable
internal fun Magic(s: Sheet, vm: AppViewModel) {
    val creation = s.karmaLedger != null
    // An adept has powers and no tradition; a mystic adept has both.
    val m = s.magic?.takeIf { s.isMagician || s.powers == null } ?: chummer.core.engine.Sheet.MagicLines("", emptyList())
    val showMagician = s.isMagician || s.powers == null
    var choosingTradition by remember { mutableStateOf(false) }
    var addingSpell by remember { mutableStateOf(false) }
    var addingPreparation by remember { mutableStateOf(false) }
    var addingPower by remember { mutableStateOf(false) }
    var initiating by remember { mutableStateOf(false) }
    var pickingMeta by remember { mutableStateOf(false) }
    var pickingArt by remember { mutableStateOf(false) }
    var addingSpirit by remember { mutableStateOf(false) }
    var editingSpirit by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        s.powers?.let { pp -> adeptPowerItems(pp, vm, s.isCareer) { addingPower = true } }
        s.initiation?.let { initiationItems(it, vm, { initiating = true }, { pickingMeta = true }, { pickingArt = true }, { more = it }) }
        if (showMagician) item {
            Section("Tradition") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.tradition.ifEmpty { "None chosen yet" }, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    if (creation) TextButton(onClick = { choosingTradition = true }) { Text(if (m.tradition.isEmpty()) "Choose" else "Change") }
                }
                m.drainPool?.let { Small("Drain resistance  $it dice" + if (m.drainAttributes.isNotBlank()) "  (${m.drainAttributes})" else "") }
            }
        }
        if (showMagician) item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("// SPELLS", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            }
        }
        if (showMagician && m.spells.isEmpty()) item { Text("No spells.", style = MaterialTheme.typography.bodySmall) }
        items(m.spells, key = { it.guid }) { sp ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sp.name, fontWeight = FontWeight.Bold)
                    Small(listOfNotNull(if (sp.alchemical) "PREPARATION" else null, sp.category, "type ${sp.type}", sp.range, "duration ${sp.duration}", "drain ${sp.dv}").filter { it.isNotBlank() }.joinToString("  ·  "))
                    sp.pool?.let { Small("Cast with ${sp.skill}: $it dice") }
                    Small(sp.descriptors)
                }
                if (creation) StepButton("×", 36) { vm.removeSpell(sp.guid) }
            }
        }
        s.spirits?.takeIf { showMagician }?.let { sec ->
            item {
                Column(Modifier.padding(top = 10.dp)) {
                    Text("// SPIRITS", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Small("${sec.bound} of ${sec.boundLimit} bound  ·  force up to ${sec.maxForce}")
                }
            }
            if (sec.spirits.isEmpty()) item { Text("No spirits.", style = MaterialTheme.typography.bodySmall) }
            items(sec.spirits, key = { it.guid }) { sp ->
                Row(Modifier.fillMaxWidth().clickable { editingSpirit = sp.guid }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sp.name + if (sp.critterName.isNotBlank()) " \"${sp.critterName}\"" else "", fontWeight = FontWeight.Bold)
                        Small("force ${sp.force}  ·  ${sp.services} services  ·  ${if (sp.bound) "bound" else "not bound"}${if (sp.fettered) "  �  fettered" else ""}")
                    }
                    StepButton("×", 36) { vm.removeSpirit(sp.guid) }
                }
            }
            item { TerminalButton("+ Spirit", { addingSpirit = true }, Modifier.fillMaxWidth().padding(vertical = 8.dp), enabled = sec.maxForce > 0) }
        }
    }
    // Creation adds spells for free points; career pays karma (the picker shows the price).
    if ((creation || s.isCareer) && showMagician) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalButton("+ Spell", { addingSpell = true }, Modifier.weight(1f))
        TerminalButton("+ Prep", { addingPreparation = true }, Modifier.weight(1f))
    }
    }
    if (addingPower) AddPowerDialog(vm) { addingPower = false }
    s.spirits?.let { sec ->
        sec.spirits.firstOrNull { it.guid == editingSpirit }?.let { SpriteSheet(it, sec.maxForce, true, vm, spirit = true) { editingSpirit = null } }
        if (addingSpirit) {
            val options = remember { vm.spiritOptions().map { PickItem(it.id, it.name, "force ${sec.maxForce}  ·  ${it.source}") } }
            PickerSheet("Add a spirit", options, { vm.addSpirit(it) }, note = "Starts at the highest force you can summon; change it afterwards.") { addingSpirit = false }
        }
    }
    s.initiation?.let { sec ->
        if (initiating) InitiateSheet(sec, vm) { initiating = false }
        if (pickingMeta) MetamagicPicker(sec, vm) { pickingMeta = false }
        if (pickingArt) ArtPicker(vm) { pickingArt = false }
        more?.let { GradeItemPicker(it, sec, vm) { more = null } }
    }
    if (choosingTradition) {
        val options = remember { vm.traditionOptions().map { PickItem(it.id, it.name, "Drain ${it.drain}") } }
        PickerSheet("Choose a tradition", options, { vm.setTradition(it) }) { choosingTradition = false }
    }
    if (addingSpell || addingPreparation) {
        val prep = addingPreparation
        val spellCoster = remember { vm.careerSpellCoster() }
        val options = remember(prep) { vm.spellOptions().map { PickItem(it.id, it.name, listOf(it.category, "type ${it.type}", it.range, "drain ${it.dv}", spellCoster(it.id, prep)?.let { c -> "costs $c karma" }.orEmpty()).filter { x -> x.isNotBlank() }.joinToString("  ·  ")) } }
        PickerSheet(if (prep) "Add a preparation" else "Add a spell", options, { vm.addSpell(it, prep) }) { addingSpell = false; addingPreparation = false }
    }
}

/** A sprite's name, level, tasks owed and registration. */
@Composable
internal fun SpriteSheet(sp: chummer.core.engine.SpriteLine, maxLevel: Int, career: Boolean, vm: AppViewModel, spirit: Boolean = false, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(sp.critterName) }
    var level by remember { mutableStateOf(sp.force) }
    var tasks by remember { mutableStateOf(sp.services) }
    var registered by remember { mutableStateOf(if (sp.bound) "Yes" else "No") }
    TerminalSheet(sp.name, onDismiss) { close ->
        TerminalField(name, { name = it }, "name")
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Level $level of $maxLevel", Modifier.weight(1f))
            StepButton("-", 44) { if (level > 1) level-- }
            StepButton("+", 44) { if (level < maxLevel) level++ }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tasks owed $tasks", Modifier.weight(1f))
            StepButton("-", 44) { if (tasks > 0) tasks-- }
            StepButton("+", 44) { tasks++ }
        }
        if (career || spirit) ChoiceChips(if (spirit) "Bound" else "Registered", listOf("Yes" to "Yes", "No" to "No"), registered, { registered = it })
        if (spirit) {
            if (sp.fettered) TerminalButton("Free from fetter (Magic comes back)", { vm.unfetterSpirit(sp.guid); close() }, Modifier.fillMaxWidth().padding(top = 8.dp))
            else TerminalButton("Fetter (${vm.fetteringCost(sp.force)} karma, costs 1 Magic)", { vm.fetterSpirit(sp.guid); close() }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        TerminalButton("Save", { if (spirit) vm.updateSpirit(sp.guid, name.trim(), level, tasks, registered == "Yes") else vm.updateSprite(sp.guid, name.trim(), level, tasks, registered == "Yes"); close() }, Modifier.fillMaxWidth().padding(vertical = 12.dp), filled = true)
    }
}
