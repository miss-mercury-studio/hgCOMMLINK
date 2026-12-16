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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

/** A technomancer's complex forms: how many are free, how many fit, and what one more costs. */
@Composable
internal fun Resonance(s: Sheet, vm: AppViewModel) {
    val section = s.complexForms ?: return
    val career = s.isCareer
    var adding by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf<String?>(null) }
    var addingSprite by remember { mutableStateOf(false) }
    var editingSprite by remember { mutableStateOf<String?>(null) }
    var initiating by remember { mutableStateOf(false) }
    var pickingMeta by remember { mutableStateOf(false) }
    var pickingArt by remember { mutableStateOf(false) }
    var addingSpirit by remember { mutableStateOf(false) }
    var editingSpirit by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf<String?>(null) }
    val full = section.forms.size >= section.limit
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Text("// COMPLEX FORMS", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Small(
                    "${section.forms.size} of ${section.limit} known" + if (!career) "  ·  ${section.free} free, then ${section.price} karma each" else "  ·  ${section.price} karma each",
                )
            }
            if (section.forms.isEmpty()) item { Text("No complex forms.", style = MaterialTheme.typography.bodySmall) }
            items(section.forms, key = { it.guid }) { f ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name + if (f.extra.isNotBlank()) " (${f.extra})" else "", fontWeight = FontWeight.Bold)
                        Small(listOf("target ${f.target}", "duration ${f.duration}", "fade ${f.fade}").joinToString("  ·  "))
                    }
                    if (!career) StepButton("×", 36) { vm.removeComplexForm(f.guid) }
                }
            }
            item {
                Text("// SPRITES", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                Small("${section.sprites.count { it.bound }} of ${section.spriteLimit} registered  ·  level up to ${section.spriteMax}")
            }
            if (section.sprites.isEmpty()) item { Text("No sprites.", style = MaterialTheme.typography.bodySmall) }
            items(section.sprites, key = { it.guid }) { sp ->
                Row(Modifier.fillMaxWidth().clickable { editingSprite = sp.guid }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sp.name + if (sp.critterName.isNotBlank()) " \"${sp.critterName}\"" else "", fontWeight = FontWeight.Bold)
                        Small("level ${sp.force}  ·  ${sp.services} tasks  ·  ${if (sp.bound) "registered" else "not registered"}")
                    }
                    StepButton("×", 36) { vm.removeSprite(sp.guid) }
                }
            }
            s.initiation?.let { initiationItems(it, vm, { initiating = true }, { pickingMeta = true }, { pickingArt = true }, { more = it }) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton(if (full) "Forms full" else "+ Form", { if (!full) adding = true }, Modifier.weight(1f))
            val spritesFull = section.sprites.count { it.bound } >= section.spriteLimit
            // In career a sprite can still be compiled when the registered limit is reached; it is then added unregistered.
            TerminalButton(if (spritesFull && !career) "Sprites spritesFull" else if (spritesFull) "+ Sprite (unregistered)" else "+ Sprite", { if (!spritesFull || career) addingSprite = true }, Modifier.weight(1f))
        }
    }
    if (adding) {
        val options = remember { vm.complexFormOptions().map { PickItem(it.id, it.name, listOf("target ${it.target}", "duration ${it.duration}", "fade ${it.fade}", it.source).filter { x -> x.isNotBlank() }.joinToString("  ·  ")) } }
        PickerSheet("Add a complex form", options, {
            val o = vm.complexFormOptions().first { x -> x.id == it }
            if (o.needsChoice) choosing = it else vm.addComplexForm(it)
        }) { adding = false }
    }
    s.initiation?.let { sec ->
        if (initiating) InitiateSheet(sec, vm) { initiating = false }
        if (pickingMeta) MetamagicPicker(sec, vm) { pickingMeta = false }
        if (pickingArt) ArtPicker(vm) { pickingArt = false }
        more?.let { GradeItemPicker(it, sec, vm) { more = null } }
    }
    section.sprites.firstOrNull { it.guid == editingSprite }?.let { SpriteSheet(it, section.spriteMax, career, vm) { editingSprite = null } }
    if (addingSprite) {
        val options = remember { vm.spriteOptions().map { PickItem(it.id, it.name, "level ${section.spriteMax}  ·  ${it.source}") } }
        PickerSheet("Add a sprite", options, { vm.addSprite(it, "") }) { addingSprite = false }
    }
    choosing?.let { id ->
        // Forms named "[Matrix Attribute]" are learned for one of the four attributes.
        val attrs = listOf("Attack", "Sleaze", "Data Processing", "Firewall").map { PickItem(it, it, "") }
        PickerSheet("Which Matrix attribute?", attrs, { vm.addComplexForm(id, it) }) { choosing = null }
    }
}
