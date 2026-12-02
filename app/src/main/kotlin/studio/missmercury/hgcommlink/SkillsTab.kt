package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable

import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet
import chummer.core.engine.SkillResult

@Composable
internal fun Skills(s: Sheet, vm: AppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var addingKnowledge by remember { mutableStateOf(false) }
    var groupsOpen by rememberSaveable { mutableStateOf(false) }
    val q = query.trim()
    fun matches(r: SkillResult) = q.isEmpty() || r.name.contains(q, ignoreCase = true)
    val buy = if (s.karmaLedger != null) vm else null
    val career = s.career
    val karma = s.karma.toIntOrNull() ?: 0
    val ratedAtOpen = remember { s.activeSkills.filter { it.rating > 0 }.map { it.name }.toSet() }
    Column(Modifier.fillMaxSize()) {
        TerminalField(query, { query = it }, "search skills", Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            // Skill groups: folded away until wanted, since there are eleven of them.
            if ((buy != null || career != null) && q.isEmpty() && s.skillGroups.isNotEmpty()) {
                item {
                    val bought = s.skillGroups.count { it.rank > 0 }
                    CollapsibleHeader("Skill groups", groupsOpen, { groupsOpen = !groupsOpen }, summary = if (bought > 0) "$bought bought" else null)
                }
                if (groupsOpen) itemsIndexed(s.skillGroups, key = { i, it -> "g-$i-" + it.name }) { _, g ->
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(g.name, color = if (g.rank > 0) Quicksilver else MutedSilver)
                                // Chummer locks a group once its member skills differ; say so instead of leaving dead buttons.
                                if (g.locked) Text("locked: its skills differ", style = MaterialTheme.typography.labelSmall, color = DrainAmber)
                            }
                            if (career != null) {
                                Text("${g.rank}", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                                if (!g.locked) UpgradeButton(career.groupCosts[g.name], karma) { vm.improveGroup(g.name) }
                            } else {
                                if (!g.locked) StepButton("−", 44) { vm.changeSkillGroup(g.name, -1) }
                                Text("${g.rank}", Modifier.width(24.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                                if (!g.locked) StepButton("+", 44) { vm.changeSkillGroup(g.name, 1) }
                            }
                        }
                        Hairline(color = TerminalGrid.copy(alpha = 0.6f))
                    }
                }
            }
            // Knowledge skills and languages come before the long list of active skills, in one panel.
            val knowledge = s.knowledge.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            if (knowledge.isNotEmpty() || (buy != null && q.isEmpty())) item(key = "knowledge") {
                val l = s.karmaLedger
                TerminalCard(
                    "Knowledge", Modifier.padding(top = 8.dp, bottom = 4.dp),
                    trailing = l?.let { "FREE ${it.knowledgePointsLeft}/${it.knowledgePoints}" },
                    accent = if (l != null && l.knowledgePointsLeft < 0) CriticalRed else PhosphorGreen,
                ) {
                    if (knowledge.isEmpty()) Text("None yet. Add one with the button below.", style = MaterialTheme.typography.bodySmall, color = MutedSilver)
                    // Languages first, then the other kinds, each under its own small label.
                    knowledge.groupBy { it.type.ifBlank { "Other" } }.toList()
                        .sortedWith(compareBy({ it.first != "Language" }, { it.first })).forEach { (type, list) ->
                            Text(type.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                            list.forEach { k -> KnowledgeRow(k, buy, career?.skillCosts?.get(k.guid), career != null, karma) { vm.improveSkill(k.guid) } }
                        }
                }
            }
            // Skills the character has come first; the rest are listed after, as Chummer does.
            // The split is taken when the tab opens, so buying a first rank does not move the row out from under the finger (issue #4).
            val (rated, unrated) = s.activeSkills.filter(::matches).partition { it.name in ratedAtOpen }
            if (rated.isNotEmpty()) item { SubHeader("Active skills") }
            // Keys carry the position: a character file can hold a blank or repeated skill name, and a repeated key crashes the list.
            itemsIndexed(rated, key = { i, it -> "a-$i-" + it.name }) { _, it -> SkillRow(it, buy, career, karma, vm, s.skillSpecs[it.name]) }
            if (unrated.isNotEmpty()) item { SubHeader(if (rated.isEmpty()) "Active skills" else "Other skills") }
            itemsIndexed(unrated, key = { i, it -> "u-$i-" + it.name }) { _, it -> SkillRow(it, buy, career, karma, vm, s.skillSpecs[it.name]) }
        }
        if (buy != null) PinnedAction("+ Knowledge skill") { addingKnowledge = true }
    }
    if (addingKnowledge) AddKnowledgeSheet(vm) { addingKnowledge = false }
}

@Composable
private fun KnowledgeRow(k: Sheet.KnowledgeLine, buy: AppViewModel?, upgradeCost: Int? = null, inCareer: Boolean = false, karma: Int = 0, onUpgrade: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        if (buy != null) StepButton("×", 36, CriticalRed.copy(alpha = 0.85f)) { buy.removeKnowledge(k.guid) }
        Column(Modifier.weight(1f)) {
            Text(k.name)
            if (k.native) Tag("native", PhosphorGreen)
            else Text("${k.points} pts · ${k.karma} karma", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
        }
        if (buy != null && !k.native) {
            StepButton("−", 44) { buy.changeKnowledge(k.guid, -1) }
            Text("${k.points + k.karma}", Modifier.width(22.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            StepButton("+", 44) { buy.changeKnowledge(k.guid, 1) }
        } else if (!k.native) {
            Text("${k.points + k.karma}", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium)
            if (inCareer) UpgradeButton(upgradeCost, karma, onUpgrade)
        }
        PoolBox(if (k.native) "N" else "${k.pool}", lit = true)
    }
}

/** Pick a knowledge skill or language from the game data (typing your own name comes later). */
@Composable
private fun AddKnowledgeSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val items = remember { vm.knowledgeOptions().map { PickItem(it.id, it.name, it.category, it.category) } }
    var native by remember { mutableStateOf(false) }
    PickerSheet(
        "Add knowledge skill", items, onPick = { id -> vm.addKnowledge(id, native && items.first { it.id == id }.group == "Language") },
        header = {
            Row(
                Modifier.fillMaxWidth().clickable { native = !native }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (native) "[■]" else "[ ]", style = MaterialTheme.typography.labelLarge, color = PhosphorGreen)
                Text("  NATIVE LANGUAGE", style = MaterialTheme.typography.labelMedium, color = if (native) PhosphorGreen else Quicksilver)
                Text("  free, for a language", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun SkillRow(r: SkillResult, buy: AppViewModel?, career: Sheet.CareerLines? = null, karma: Int = 0, vm: AppViewModel? = null, spec: chummer.core.engine.SkillSpecInfo? = null) {
    val unrated = r.rating == 0
    var speccing by remember { mutableStateOf(false) }
    val guid = career?.skillIds?.get(r.name)
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.name, color = if (unrated) MutedSilver else Quicksilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.attribute, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                    if (!unrated) Pips(r.rating, r.ratingMaximum)
                    else Text(if (r.canDefault) "default" else "no default", style = MaterialTheme.typography.labelSmall, color = if (r.canDefault) MutedSilver else DrainAmber)
                    // Creation: the skill's specialization (tap to take it off), or a way to add one once the skill has a rating.
                    if (buy != null && spec != null) {
                        if (spec.spec.isNotEmpty()) Text("spec: ${spec.spec} ×", Modifier.clickable { buy.removeCreationSpec(spec.specGuid) }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorGreen)
                        else if (spec.canAdd) Text("+spec", Modifier.clickable { speccing = true }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorGreen)
                    }
                    val specCost = guid?.let { career?.specCosts?.get(it) }
                    if (specCost != null) Text("+spec $specCost", Modifier.clickable { speccing = true }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = if (specCost <= karma) PhosphorGreen else MutedSilver)
                }
            }
            if (buy != null) {
                StepButton("−", 44) { buy.changeSkill(r.name, -1) }
                Text("${r.rating}", Modifier.width(22.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                StepButton("+", 44) { buy.changeSkill(r.name, 1) }
            } else if (career != null && vm != null) {
                if (guid != null) UpgradeButton(career.skillCosts[guid], karma) { vm.improveSkill(guid) }
            }
            PoolBox(if (unrated && !r.canDefault) "–" else "${r.pool}", lit = !unrated)
        }
        Hairline(color = TerminalGrid.copy(alpha = 0.6f))
    }
    if (speccing && buy != null && spec != null) {
        SpecializationSheet(r.name, 0, spec.choices, 0, { buy.addCreationSpec(spec.skillGuid, it, r.name) }, { speccing = false }, note = "Costs a skill point (karma where the skill has to pay with karma).")
    }
    if (speccing && guid != null && career != null && vm != null) {
        SpecializationSheet(r.name, career.specCosts[guid] ?: 0, career.specChoices[guid].orEmpty(), karma, { vm.addSpecialization(guid, it) }, { speccing = false })
    }
}
