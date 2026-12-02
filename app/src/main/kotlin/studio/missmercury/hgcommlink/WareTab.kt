package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

@Composable
internal fun Ware(g: chummer.core.engine.SheetSections, essence: Double, s: Sheet, vm: AppViewModel) {
    val canBuy = s.career != null || s.creationBuy != null
    val pluginRoom = s.career?.pluginCapacity ?: s.creationBuy?.pluginCapacity
    var buying by remember { mutableStateOf<Boolean?>(null) }
    var plugging by remember { mutableStateOf<chummer.core.engine.SheetSections.WareLine?>(null) }
    var selling by remember { mutableStateOf<Pair<String, String>?>(null) }
    var upgrading by remember { mutableStateOf<Pair<chummer.core.engine.SheetSections.WareLine, chummer.core.engine.WareUpgrade>?>(null) }
    selling?.let { (guid, name) -> SellSheet(name, { pct -> vm.sellPurchase(guid, pct) }, { vm.discardPurchase(guid) }) { selling = null } }
    upgrading?.let { (w, up) ->
        ConfirmSheet(
            "Upgrade ${w.name}",
            "Move it from ${up.from} to ${up.to} for ¥${formatNuyen(up.cost)}? Only the difference in price is charged (plug-ins in it are upgraded too), and you can undo it from the log.",
            "Upgrade", { vm.upgradeWare(w.guid) }, { upgrading = null },
        )
    }
    val upgrades = s.career?.wareUpgrades.orEmpty()
    // In creation an item can be edited in place (grade and rating): tapping its card opens the editor.
    val edits = s.creationBuy?.wareEdits.orEmpty()
    var editing by remember { mutableStateOf<String?>(null) }
    fun find(guid: String): chummer.core.engine.SheetSections.WareLine? {
        fun walk(list: List<chummer.core.engine.SheetSections.WareLine>): chummer.core.engine.SheetSections.WareLine? =
            list.firstNotNullOfOrNull { if (it.guid == guid) it else walk(it.children) }
        return walk(g.ware)
    }
    editing?.let { guid ->
        val item = find(guid)
        val info = edits[guid]
        if (item != null && info != null) WareEditSheet(item, info, vm, s.nuyen) { editing = null } else editing = null
    }
    val (bio, cyber) = g.ware.partition { it.isBioware }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TelemetryStrip(listOf("ESSENCE" to formatEssence(essence), "CYBERWARE" to cyber.size.toString(), "BIOWARE" to bio.size.toString())) }
        for ((title, list, accent) in listOf(Triple("Cyberware", cyber, PhosphorGreen), Triple("Bioware", bio, AstralMagenta))) {
            if (list.isEmpty()) continue
            item { GroupHeader(title, list.size, accent) }
            items(list, key = { it.guid.ifEmpty { it.name } }) { w ->
                WareCard(
                    w, accent, pluginRoom?.get(w.guid), upgrades[w.guid], edits,
                    onEdit = { editing = it }, onUpgrade = { upgrading = w to upgrades.getValue(w.guid) },
                    onRemove = if (s.creationBuy != null) ({ vm.removePurchase(w.guid) }) else null,
                    onSell = if (s.career != null && w.guid.isNotEmpty()) ({ selling = w.guid to w.name }) else null,
                    onPlug = { plugging = w },
                )
            }
        }
        if (g.ware.isEmpty()) item { Text("No augmentations.", color = MutedSilver) }
    }
    if (canBuy) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalButton("+ Cyberware", { buying = false }, Modifier.weight(1f))
        TerminalButton("+ Bioware", { buying = true }, Modifier.weight(1f))
    }
    }
    buying?.let { BuyWareDialog(it, vm, s.nuyen, essence) { buying = null } }
    plugging?.let { w -> BuyWareDialog(w.isBioware, vm, s.nuyen, essence, parent = w) { plugging = null } }
}

/**
 * One installed ware item as a card. In creation the card is tappable (when it can be edited) and says so; plug-ins sit inside it behind a rule.
 */
@Composable
private fun WareCard(
    w: chummer.core.engine.SheetSections.WareLine, accent: Color, capacityLeft: Double?, upgrade: chummer.core.engine.WareUpgrade?,
    edits: Map<String, chummer.core.engine.WareEditInfo>, onEdit: (String) -> Unit, onUpgrade: () -> Unit, onRemove: (() -> Unit)?, onSell: (() -> Unit)?, onPlug: () -> Unit,
) {
    val editable = w.guid.isNotEmpty() && w.guid in edits
    ItemCard(accent) {
        Column(Modifier.fillMaxWidth().then(if (editable) Modifier.clickable { onEdit(w.guid) } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardTitle(w.name, trailing = wareEssence(w), hint = if (editable) "EDIT ›" else null)
            CardTags(wareTags(w))
        }
        if (w.children.isNotEmpty()) {
            // Plug-ins sit inside the card behind a rule, so it is clear what belongs to what.
            Box(Modifier.fillMaxWidth().padding(start = 4.dp).drawBehind { drawRect(accent.copy(alpha = 0.35f), size = androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) }) {
                Column(Modifier.fillMaxWidth().padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.children.forEach { c ->
                        val childEditable = c.guid.isNotEmpty() && c.guid in edits
                        Column(Modifier.fillMaxWidth().then(if (childEditable) Modifier.clickable { onEdit(c.guid) } else Modifier)) {
                            CardTitle(c.name, trailing = wareEssence(c), hint = if (childEditable) "EDIT ›" else null, bold = false)
                            CardTags(wareTags(c))
                        }
                    }
                }
            }
        }
        if (upgrade != null || onRemove != null || onSell != null || capacityLeft != null) CardActions {
            // Career: one grade up for the difference in price. Dimmed and inert when the character cannot pay it.
            if (upgrade != null) CardAction("Upgrade to ${upgrade.to}  ¥${formatNuyen(upgrade.cost)}", onUpgrade, accent = PhosphorGreen, enabled = upgrade.affordable)
            if (capacityLeft != null) CardAction(
                if (capacityLeft > 0) "+ Plug-in  (${"%.0f".format(java.util.Locale.ROOT, capacityLeft)} left)" else "Plug-ins full", onPlug, accent = Quicksilver, enabled = capacityLeft > 0,
            )
            if (onSell != null) CardAction("Sell", onSell, accent = DrainAmber)
            if (onRemove != null) CardAction("Remove", onRemove, accent = CriticalRed)
        }
    }
}

private fun wareEssence(w: chummer.core.engine.SheetSections.WareLine) = if (w.essence != 0.0) "${formatEssence(w.essence)} ESS" else null

/** The grade (when it is not Standard) and rating of an item as tags. */
private fun wareTags(w: chummer.core.engine.SheetSections.WareLine): List<Pair<String, Color>> = buildList {
    w.grade.takeIf { it.isNotBlank() && !it.equals("Standard", true) }?.let { add(it to DrainAmber) }
    if (w.rating > 0) add("Rating ${w.rating}" to MutedSilver)
}

/**
 * Change the grade and rating of an installed item in creation. Shows what it would cost and the essence it would use before and after, and
 * what you have; Apply is dimmed when the change is not allowed or cannot be paid.
 */
@Composable
private fun WareEditSheet(w: chummer.core.engine.SheetSections.WareLine, info: chummer.core.engine.WareEditInfo, vm: AppViewModel, nuyen: String, onDismiss: () -> Unit) {
    val grades = remember(w.isBioware) { vm.wareGrades(w.isBioware) }
    var grade by remember(w.guid) { mutableStateOf(info.grade) }
    var rating by remember(w.guid) { mutableStateOf(info.rating) }
    val rated = info.maxRating > 0
    val preview = vm.wareEditPreview(w.guid, grade, if (rated) rating else null)
    val changed = grade != info.grade || (rated && rating != info.rating)
    TerminalSheet("Edit ${w.name}", onDismiss) { close ->
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (info.gradeEditable && grades.size > 1) ChoiceChips("Grade", grades.map { it to it }, grade, { grade = it })
            if (rated) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("// RATING", style = MaterialTheme.typography.labelMedium, color = PhosphorGreen)
                    Text("${info.minRating} to ${info.maxRating}", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                }
                StepButton("−", 48) { rating = (rating - 1).coerceAtLeast(info.minRating) }
                Text(rating.toString(), Modifier.width(40.dp), style = MaterialTheme.typography.titleLarge, color = Quicksilver, textAlign = TextAlign.Center)
                StepButton("+", 48) { rating = (rating + 1).coerceAtMost(info.maxRating) }
            }
            if (preview != null) {
                TelemetryStrip(
                    listOf("COST" to "¥${formatNuyen(preview.cost)} → ¥${formatNuyen(preview.newCost)}", "ESSENCE" to "${formatEssence(preview.essence)} → ${formatEssence(preview.newEssence)}"),
                    accent = if (preview.problem != null) DrainAmber else PhosphorGreen,
                )
                Text(
                    preview.problem?.replaceFirstChar { it.uppercase() } ?: "You have ¥${money(nuyen)}. Only the difference is spent; plug-ins in the item are re-priced with it.",
                    style = MaterialTheme.typography.labelSmall, color = if (preview.problem != null) DrainAmber else MutedSilver,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TerminalButton("Cancel", close, Modifier.weight(1f))
                TerminalButton("Apply", { close(); vm.editWare(w.guid, grade, if (rated) rating else null) }, Modifier.weight(1f), filled = true, enabled = changed && preview != null && preview.problem == null)
            }
        }
    }
}
