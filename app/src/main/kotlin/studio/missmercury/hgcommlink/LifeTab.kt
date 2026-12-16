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

@Composable
internal fun Life(g: chummer.core.engine.SheetSections, s: Sheet, vm: AppViewModel) {
    val canBuy = s.career != null || s.creationBuy != null
    val creating = s.creationBuy != null
    var addingArt by remember { mutableStateOf(false) }
    var editingNotes by remember { mutableStateOf(false) }
    var addingLifestyle by remember { mutableStateOf(false) }
    var lifestyleFor by remember { mutableStateOf<chummer.core.engine.LifestyleOption?>(null) }
    var addingCritter by remember { mutableStateOf(false) }
    var addingProgram by remember { mutableStateOf(false) }
    var ratingFor by remember { mutableStateOf<chummer.core.engine.CritterPowerOption?>(null) }
    var addingTechnique by remember { mutableStateOf<chummer.core.engine.SheetSections.MartialArtLine?>(null) }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (g.contacts.isNotEmpty()) item { SubHeader("Contacts   (connection / loyalty)") }
        items(g.contacts) { c ->
            Column {
                Row2(c.name, "${c.connection} / ${c.loyalty}", bold = true)
                Small(listOf(c.type, c.notes).filter { it.isNotBlank() }.joinToString("  ·  "))
            }
        }
        if (g.lifestyles.isNotEmpty()) item { SubHeader("Lifestyle") }
        items(g.lifestyles) { l ->
            Column {
                Row2(l.name.ifBlank { l.type }, "¥${l.monthly}/mo", bold = true)
                Small(listOf(l.type.takeIf { l.name.isNotBlank() }, l.months.takeIf { it.isNotBlank() }?.let { "$it months paid" }, l.notes).filter { !it.isNullOrBlank() }.joinToString("  ·  "))
                if (canBuy && l.guid.isNotEmpty()) RemoveLink { if (creating) vm.removePurchase(l.guid) else vm.discardPurchase(l.guid) }
            }
        }
        s.aiPrograms?.let { progs ->
            item { SubHeader("Programs") }
            if (progs.isEmpty()) item { Text("No programs.", style = MaterialTheme.typography.bodySmall) }
            items(progs.size) { i ->
                val p = progs[i]
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (p.extra.isNotBlank()) " (${p.extra})" else "", fontWeight = FontWeight.Bold)
                        Small(if (p.advanced) "advanced program" else "program")
                    }
                    // Creation only: a program learned in career was paid for with karma and is not given back.
                    if (!s.isCareer) StepButton("×", 36) { vm.removeAiProgram(p.guid) }
                }
            }
            item { TerminalButton("+ Program", { addingProgram = true }, Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
        }
        s.critterPowers?.let { cp ->
            item { SubHeader("Critter powers") }
            if (cp.isEmpty()) item { Text("No critter powers.", style = MaterialTheme.typography.bodySmall) }
            items(cp.size) { i ->
                val p = cp[i]
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (p.extra.isNotBlank()) " (${p.extra})" else "", fontWeight = FontWeight.Bold)
                        Small(listOf(p.category, if (p.karma > 0) "${p.karma} karma" else "").filter { it.isNotBlank() }.joinToString("  ·  "))
                    }
                    if (creating) StepButton("×", 36) { vm.removeCritterPower(p.guid) }
                }
            }
            item { TerminalButton("+ Critter power", { addingCritter = true }, Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
        }
        if (g.martialArts.isNotEmpty()) item { SubHeader("Martial arts") }
        items(g.martialArts) { art ->
            Column {
                Row2(art.name, "", bold = true)
                art.techniques.forEach { (tg, tn) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("· $tn", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        if (creating) Text("×", Modifier.clickable { vm.removePurchase(tg) }.padding(horizontal = 12.dp, vertical = 6.dp), color = CriticalRed)
                    }
                }
                if (canBuy) Text("+ technique", Modifier.clickable { addingTechnique = art }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorGreen)
                if (creating) RemoveLink { vm.removePurchase(art.guid) }
            }
        }
        if (g.notes.isNotBlank() || canBuy) {
            item { SubHeader("Notes") }
            item { if (g.notes.isNotBlank()) Text(g.notes, style = MaterialTheme.typography.bodySmall) else Text("No notes.", style = MaterialTheme.typography.bodySmall, color = MutedSilver) }
            if (canBuy) item {
                Text(if (g.notes.isBlank()) "+ notes" else "edit notes", Modifier.clickable { editingNotes = true }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorGreen)
            }
        }
    }
    if (canBuy) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalButton("+ Lifestyle", { addingLifestyle = true }, Modifier.weight(1f))
        TerminalButton("+ Martial art", { addingArt = true }, Modifier.weight(1f))
    }
    }
    if (editingNotes) {
        var text by remember { mutableStateOf(g.notes) }
        TerminalSheet("Notes", onDismiss = { editingNotes = false }, tall = true) { close ->
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 220.dp), minLines = 8, placeholder = { Text("Anything you want to remember about this character") })
                TerminalButton("Save", { close(); vm.setNotes(text) }, Modifier.fillMaxWidth(), filled = true, enabled = text != g.notes)
                TerminalButton("Cancel", close, Modifier.fillMaxWidth())
            }
        }
    }
    if (addingLifestyle) {
        val options = remember { vm.lifestyleOptions() }
        PickerSheet(
            "Add a lifestyle",
            options.map { PickItem(it.id, it.name, listOf("¥${"%,.0f".format(java.util.Locale.ROOT, it.monthly)}/mo", it.source.takeIf { s -> s.isNotBlank() }?.let { s -> s + " " + it.page }).filterNotNull().joinToString("  ·  ")) },
            { id -> lifestyleFor = options.firstOrNull { it.id == id } },
            note = if (creating) "Paid from your nuyen." else "Paid from your nuyen; the log can undo it.",
        ) { addingLifestyle = false }
    }
    lifestyleFor?.let { o ->
        var months by remember(o.id) { mutableStateOf(1) }
        TerminalSheet(o.name, onDismiss = { lifestyleFor = null }) { close ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$months month${if (months == 1) "" else "s"}", Modifier.weight(1f))
                StepButton("-", 44) { if (months > 1) months-- }
                StepButton("+", 44) { if (months < 120) months++ }
            }
            TerminalButton("Add", { vm.buyLifestyle(o.id, months); close(); addingLifestyle = false }, Modifier.fillMaxWidth().padding(vertical = 12.dp), filled = true)
        }
    }
    if (addingProgram) {
        val options = remember { vm.aiProgramOptions() }
        PickerSheet(
            "Add a program",
            options.map { PickItem(it.id, it.name, listOf(if (it.advanced) "advanced" else it.category, it.needs.takeIf { n -> n.isNotBlank() }).filterNotNull().joinToString("  ·  "), if (it.advanced) "Advanced Programs" else "Programs", warn = it.needs.isNotBlank()) },
            { id -> if (options.firstOrNull { it.id == id }?.needs.isNullOrBlank()) vm.addAiProgram(id) },
            note = "A program costs ${vm.aiProgramCost(false)} karma, an advanced one ${vm.aiProgramCost(true)}.",
            keepOpenFor = { id -> options.firstOrNull { it.id == id }?.needs?.isNotBlank() == true },
        ) { addingProgram = false }
    }
    if (addingCritter) {
        val options = remember { vm.critterPowerOptions() }
        PickerSheet(
            "Add a critter power",
            options.map { PickItem(it.id, it.name, listOf(if (it.karma > 0) "${it.karma} karma" else "free", it.type.takeIf { t -> t.isNotBlank() }?.let { t -> "type $t" }, it.range.takeIf { r -> r.isNotBlank() }, it.duration.takeIf { d -> d.isNotBlank() }?.let { d -> "duration $d" }, if (it.unsupported.isNotEmpty()) "some effects not applied yet" else null).filterNotNull().joinToString("  ·  "), it.category, warn = it.unsupported.isNotEmpty()) },
            { id -> val o = options.first { it.id == id }; if (o.maxRating > 0) ratingFor = o else vm.addCritterPower(id, 0) },
            note = if (s.isCareer) "Costs karma." else "Counts against your karma.",
        ) { addingCritter = false }
    }
    ratingFor?.let { o ->
        var rating by remember(o.id) { mutableStateOf(1) }
        TerminalSheet(o.name, onDismiss = { ratingFor = null }) { close ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Rating $rating of ${o.maxRating}", Modifier.weight(1f))
                StepButton("-", 44) { if (rating > 1) rating-- }
                StepButton("+", 44) { if (rating < o.maxRating) rating++ }
            }
            TerminalButton("Add", { vm.addCritterPower(o.id, rating); close(); addingCritter = false }, Modifier.fillMaxWidth().padding(vertical = 12.dp), filled = true)
        }
    }
    if (addingArt) {
        val options = remember { vm.martialArtOptions() }
        val coster = remember { vm.martialArtCoster() }
        val known = g.martialArts.map { it.name }.toSet()
        PickerSheet(
            "Learn martial art",
            options.filter { it.name !in known }.map { o ->
                PickItem(o.id, o.name, listOfNotNull(coster(o.id)?.let { "$it karma" }, o.source.takeIf { it.isNotBlank() }?.let { it + " " + o.page }, if (o.unsupported.isNotEmpty()) "some effects not applied yet" else null).joinToString("  ·  "), warn = o.unsupported.isNotEmpty())
            },
            onPick = { vm.buyMartialArt(it) }, note = if (creating) "Costs karma; the karma card counts it." else "Costs karma now.", onDismiss = { addingArt = false },
        )
    }
    addingTechnique?.let { art ->
        val options = remember(art.name) { vm.techniqueOptions(art.name) }
        val known = art.techniques.map { it.second }.toSet()
        val price = vm.techniqueCost(art.guid) ?: 0
        PickerSheet(
            "Technique: ${art.name}", options.filter { it.name !in known }.map { PickItem(it.id, it.name, listOfNotNull(it.source.takeIf { s -> s.isNotBlank() }?.let { s -> s + " " + it.page }, if (it.unsupported.isNotEmpty()) "some effects not applied yet" else null).joinToString("  ·  "), warn = it.unsupported.isNotEmpty()) },
            onPick = { vm.buyTechnique(art.guid, it) }, note = if (price == 0) "The first technique is free." else "Costs $price karma.", onDismiss = { addingTechnique = null },
        )
    }
}
