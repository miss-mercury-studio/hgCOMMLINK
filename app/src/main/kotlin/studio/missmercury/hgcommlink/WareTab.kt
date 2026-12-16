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
    var fitting by remember { mutableStateOf<chummer.core.engine.SheetSections.WareLine?>(null) }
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
    // In creation an item's grade and rating can be changed in place.
    val edits = s.creationBuy?.wareEdits.orEmpty()
    // The item whose own sheet is open (an item or a plug-in of one); it follows the item as it changes.
    var managing by remember { mutableStateOf<String?>(null) }
    fun find(guid: String): chummer.core.engine.SheetSections.WareLine? {
        fun walk(list: List<chummer.core.engine.SheetSections.WareLine>): chummer.core.engine.SheetSections.WareLine? =
            list.firstNotNullOfOrNull { if (it.guid == guid) it else walk(it.children) }
        return walk(g.ware)
    }
    fun actions(w: chummer.core.engine.SheetSections.WareLine) = WareActions(
        edit = edits[w.guid], upgrade = upgrades[w.guid], capacityLeft = pluginRoom?.get(w.guid),
        onUpgrade = upgrades[w.guid]?.let { up -> { upgrading = w to up } },
        onPlug = if (pluginRoom?.get(w.guid) != null) ({ plugging = w }) else null,
        onFitGear = if (w.takesGear && canBuy) ({ fitting = w }) else null,
        onSell = if (s.career != null && w.guid.isNotEmpty()) ({ selling = w.guid to w.name }) else null,
        onRemove = if (s.creationBuy != null && w.guid.isNotEmpty()) ({ vm.removePurchase(w.guid) }) else null,
    )
    // What a part offers for taking it away, as on the gear tab: creation takes it back for free, career sells it.
    fun removePart(guid: String): (() -> Unit)? = if (s.creationBuy != null && guid.isNotEmpty()) ({ vm.removePurchase(guid) }) else null
    fun sellPart(guid: String, name: String): (() -> Unit)? = if (s.career != null && guid.isNotEmpty()) ({ selling = guid to name }) else null
    managing?.let { guid ->
        val item = find(guid)
        if (item == null) managing = null
        else WareSheet(item, if (item.isBioware) AstralMagenta else PhosphorGreen, ::actions, ::sellPart, ::removePart, vm, s.nuyen, onOpenPart = { managing = it }, onDismiss = { managing = null })
    }
    val (bio, cyber) = g.ware.partition { it.isBioware }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TelemetryStrip(listOf("ESSENCE" to formatEssence(essence), "CYBERWARE" to cyber.size.toString(), "BIOWARE" to bio.size.toString())) }
        for ((title, list, accent) in listOf(Triple("Cyberware", cyber, PhosphorGreen), Triple("Bioware", bio, AstralMagenta))) {
            if (list.isEmpty()) continue
            item { GroupHeader(title, list.size, accent) }
            items(list, key = { it.guid.ifEmpty { it.name } }) { w ->
                WareCard(w, accent, manage = canBuy && w.guid.isNotEmpty(), onManage = { managing = it })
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
    fitting?.let { w -> GearPluginDialog(w.guid, w.name, vm, s.nuyen, inWare = true) { fitting = null } }
    plugging?.let { w -> BuyWareDialog(w.isBioware, vm, s.nuyen, essence, parent = w) { plugging = null } }
}

/** One installed ware item as a card: what it is and what is in it. When you can change things, tapping it (or a plug-in in it) opens its own sheet. */
@Composable
private fun WareCard(w: chummer.core.engine.SheetSections.WareLine, accent: Color, manage: Boolean, onManage: (String) -> Unit) {
    ItemCard(accent) {
        Column(Modifier.fillMaxWidth().then(if (manage) Modifier.clickable { onManage(w.guid) } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardTitle(w.name, trailing = wareEssence(w), hint = if (manage) "MANAGE ›" else null)
            CardTags(wareTags(w))
        }
        // Gear the item holds (a deck in an implanted Cyberdeck), as the gear tab notes what is in an item.
        if (w.gears.isNotEmpty()) CardNote("Gear: " + w.gears.joinToString(", ") { it.name + (if (it.rating > 0) " ${it.rating}" else "") })
        if (w.children.isNotEmpty()) {
            // Plug-ins sit inside the card behind a rule, so it is clear what belongs to what.
            Box(Modifier.fillMaxWidth().padding(start = 4.dp).drawBehind { drawRect(accent.copy(alpha = 0.35f), size = androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) }) {
                Column(Modifier.fillMaxWidth().padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.children.forEach { c ->
                        val open = manage && c.guid.isNotEmpty()
                        Column(Modifier.fillMaxWidth().then(if (open) Modifier.clickable { onManage(c.guid) } else Modifier)) {
                            CardTitle(c.name, trailing = wareEssence(c), hint = if (open) "MANAGE ›" else null, bold = false)
                            CardTags(wareTags(c))
                        }
                    }
                }
            }
        }
    }
}

internal fun wareEssence(w: chummer.core.engine.SheetSections.WareLine) = if (w.essence != 0.0) "${formatEssence(w.essence)} ESS" else null

/** The grade (when it is not Standard) and rating of an item as tags. */
internal fun wareTags(w: chummer.core.engine.SheetSections.WareLine): List<Pair<String, Color>> = buildList {
    w.grade.takeIf { it.isNotBlank() && !it.equals("Standard", true) }?.let { add(it to DrainAmber) }
    if (w.rating > 0) add("Rating ${w.rating}" to MutedSilver)
}
