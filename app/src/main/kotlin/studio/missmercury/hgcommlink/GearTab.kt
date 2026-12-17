package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

@Composable
internal fun Gear(g: chummer.core.engine.SheetSections, s: Sheet, vm: AppViewModel) {
    val canBuy = s.career != null || s.creationBuy != null
    val creating = s.creationBuy != null
    var buying by remember { mutableStateOf<String?>(null) }
    var attaching by remember { mutableStateOf<Pair<String, String>?>(null) }
    var installing by remember { mutableStateOf<Pair<String, Double?>?>(null) }
    var selling by remember { mutableStateOf<Pair<String, String>?>(null) }
    var managing by remember { mutableStateOf<String?>(null) }
    // The vehicle whose sheet is open, and the vehicle a mod or gear is being picked for.
    var managingVehicle by remember { mutableStateOf<String?>(null) }
    var modding by remember { mutableStateOf<String?>(null) }
    var gearingVehicle by remember { mutableStateOf<String?>(null) }
    var warePart by remember { mutableStateOf<String?>(null) }
    val career = s.career != null
    selling?.let { (guid, name) -> SellSheet(name, { pct -> vm.sellPurchase(guid, pct) }, { vm.discardPurchase(guid) }) { selling = null } }
    // What a card offers for taking an item away: creation takes it back for free, career sells it.
    fun remove(guid: String): (() -> Unit)? = if (creating && guid.isNotEmpty()) ({ vm.removePurchase(guid) }) else null
    fun sell(guid: String, name: String): (() -> Unit)? = if (career && guid.isNotEmpty()) ({ selling = guid to name }) else null
    // A weapon's own sheet: clips, ammunition, accessories, selling. It follows the weapon as it changes.
    managing?.let { guid ->
        val w = g.weapons.firstOrNull { it.guid == guid }
        if (w == null) managing = null
        else WeaponSheet(
            w, vm, s.nuyen, career = career, creating = creating, onAccessory = { attaching = "accessory" to guid },
            onSell = if (w.removable) sell(guid, w.name) else null, onRemove = if (w.removable) remove(guid) else null, onDismiss = { managing = null },
        )
    }
    // A vehicle's own sheet: its mods and gear, adding either, selling. It follows the vehicle as it changes.
    managingVehicle?.let { guid ->
        val v = g.vehicles.firstOrNull { it.guid == guid }
        if (v == null) managingVehicle = null
        else VehicleSheet(
            v, vm, onAddMod = { modding = guid }, onAddGear = { gearingVehicle = guid }, onAddWare = { warePart = it },
            onSell = sell(guid, v.name), onRemove = remove(guid),
            sell = { id, n -> sell(id, n) }, remove = { id -> remove(id) }, onDismiss = { managingVehicle = null },
        )
    }
    val armorCount = g.armorSets.sumOf { it.items.size }
    // Naming a set (an empty id is a new one), and the armor whose sheet is open.
    var namingSet by remember { mutableStateOf<Pair<String, String>?>(null) }
    var managingArmor by remember { mutableStateOf<String?>(null) }
    var managingSet by remember { mutableStateOf<String?>(null) }
    var managingGear by remember { mutableStateOf<String?>(null) }
    var pluggingInto by remember { mutableStateOf<Pair<String, String>?>(null) }
    namingSet?.let { (guid, current) ->
        var text by remember(guid) { mutableStateOf(current) }
        TerminalSheet(if (guid.isEmpty()) "New armor set" else "Rename set", { namingSet = null }) { close ->
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TerminalField(text, { text = it }, "name (Runner Armor, Social, ...)")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TerminalButton("Cancel", close, Modifier.weight(1f))
                    TerminalButton("Save", { close(); if (guid.isEmpty()) vm.addArmorSet(text) else vm.renameArmorSet(guid, text) }, Modifier.weight(1f), filled = true, enabled = text.isNotBlank())
                }
            }
        }
    }
    // A gear item's own sheet: what is inside it, adding a plug-in, selling.
    managingGear?.let { guid ->
        val line = g.gear.firstOrNull { it.guid == guid }
        if (line == null) managingGear = null
        else GearSheet(
            line, { id, name -> sell(id, name) }, { id -> remove(id) },
            onPlugIn = if (line.pluggable) ({ pluggingInto = guid to line.name }) else null,
            onToggle = { id, on -> vm.setGearEquipped(id, on) }, onDismiss = { managingGear = null },
        )
    }
    pluggingInto?.let { (guid, name) -> GearPluginDialog(guid, name, vm, s.nuyen) { pluggingInto = null } }
    // A set's own sheet: wear it all, what is in it, adding and taking out armor.
    managingSet?.let { guid ->
        val set = g.armorSets.firstOrNull { it.guid == guid }
        if (set == null) managingSet = null
        else ArmorSetSheet(
            set, g.armorSets.filter { it.guid != guid }.flatMap { other -> other.items.map { it to other.name } }, vm,
            onRename = { namingSet = guid to set.name }, onOpenArmor = { managingArmor = it }, onDismiss = { managingSet = null },
        )
    }
    // An armor's own sheet: wear it, its set, its mods and gear, selling. It follows the armor as it changes.
    managingArmor?.let { guid ->
        val found = g.armorSets.firstNotNullOfOrNull { set -> set.items.firstOrNull { it.guid == guid }?.let { set to it } }
        if (found == null) managingArmor = null
        else ArmorSheet(
            found.second, found.first.guid, g.armorSets, vm,
            onAddMod = { attaching = "mod" to guid },
            onAddGear = if ((found.second.capacityLeft ?: 0.0) > 0.0) ({ installing = guid to found.second.capacityLeft }) else null,
            onSell = sell(guid, found.second.name), onRemove = remove(guid),
            sell = { id, n -> sell(id, n) }, remove = { id -> remove(id) }, onDismiss = { managingArmor = null },
        )
    }
    Column(Modifier.fillMaxSize()) {
    // One gear card; the gear list and the drugs list below both use it.
    val gearCard: @Composable (chummer.core.engine.SheetSections.GearLine) -> Unit = { it ->
        // Gear comes in dozens, so its cards are compact: the tags and the one action (sell in career, remove in creation) share a line.
        // Gear with something plugged in, or that takes plug-ins, opens its own sheet when you can change things.
        val manage = canBuy && it.guid.isNotEmpty() && (it.parts.isNotEmpty() || it.pluggable)
        ItemCard(Quicksilver, compact = true) {
            Column(Modifier.fillMaxWidth().then(if (manage) Modifier.clickable { managingGear = it.guid } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardTitle(if (it.extra.isBlank()) it.name else "${it.name} (${it.extra})", trailing = if (it.quantity != "1") "x${it.quantity}" else null, hint = if (manage) "MANAGE ›" else null)
            val tags = buildList {
                it.category.takeIf { c -> c.isNotBlank() }?.let { c -> add(c to MutedSilver) }
                if (it.rating > 0) add("Rating ${it.rating}" to MutedSilver)
                if (it.loaded) add("Loaded" to PhosphorGreen)
                if (it.active) add("Active commlink" to PhosphorGreen)
            }
            val gone: Pair<String, () -> Unit>? = sell(it.guid, it.name)?.let { x -> "Sell" to x } ?: remove(it.guid)?.let { x -> "Remove" to x }
            val merge = it.mergeable && canBuy && it.guid.isNotEmpty()
            if (tags.isNotEmpty() || gone != null || merge || (it.commlink && canBuy && it.guid.isNotEmpty())) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f)) { CardTags(tags) }
                if (merge) CardAction("Merge", { vm.mergeGear(it.guid) }, accent = Quicksilver)
                if (it.commlink && canBuy && it.guid.isNotEmpty()) CardAction(if (it.active) "Not active" else "Make active", { vm.setActiveCommlink(it.guid, !it.active) }, accent = Quicksilver)
                if (gone != null) CardAction(gone.first, gone.second, accent = if (gone.first == "Sell") DrainAmber else CriticalRed)
            }
            if (it.matrix.isNotBlank()) CardNote(it.matrix)
            if (it.children.isNotEmpty()) CardNote("Includes: " + it.children.joinToString(", "))
            }
        }
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TelemetryStrip(listOf("ARMOR" to armorCount.toString(), "WEAPONS" to g.weapons.size.toString(), "VEHICLES" to g.vehicles.size.toString(), "GEAR" to g.gear.size.toString())) }
        if (armorCount > 0 || g.armorSets.isNotEmpty()) item { GroupHeader("Armor", armorCount, PhosphorGreen) }
        if (canBuy && armorCount > 0) item { CardActions { CardAction("+ New armor set", { namingSet = "" to "" }, accent = Quicksilver) } }
        for (set in g.armorSets) {
            if (set.guid.isNotEmpty()) item(key = "set-${set.guid}") {
                ItemCard(Quicksilver, compact = true) {
                    Column(Modifier.fillMaxWidth().then(if (canBuy) Modifier.clickable { managingSet = set.guid } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardTitle(set.name, trailing = "SET", hint = if (canBuy) "MANAGE ›" else null, bold = true)
                        CardTags(buildList {
                            add("${set.items.count { it.equipped }} of ${set.items.size} worn" to if (set.items.any { it.equipped }) PhosphorGreen else MutedSilver)
                        })
                    }
                }
            }
            items(set.items) { a ->
                // The card says what the armor is and what is on it; tapping it (when you can change things) opens its sheet.
                val manage = canBuy && a.guid.isNotEmpty()
                ItemCard(if (a.equipped) PhosphorGreen else MutedSilver) {
                    Column(Modifier.fillMaxWidth().then(if (manage) Modifier.clickable { managingArmor = a.guid } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardTitle(a.name, trailing = "ARMOR ${a.value}", hint = if (manage) "MANAGE ›" else null)
                        CardTags(buildList {
                            add((if (a.equipped) "Worn" else "Off") to if (a.equipped) PhosphorGreen else DrainAmber)
                            set.name.takeIf { it.isNotBlank() }?.let { add(it to Quicksilver) }
                            a.parts.count { it.isMod }.takeIf { it > 0 }?.let { add("$it mod${if (it > 1) "s" else ""}" to MutedSilver) }
                            a.parts.count { !it.isMod }.takeIf { it > 0 }?.let { add("$it gear" to MutedSilver) }
                            a.parts.filter { !it.equipped }.forEach { add("${it.name} off" to DrainAmber) }
                            a.capacityLeft?.let { add("capacity %.0f".format(java.util.Locale.ROOT, it) to MutedSilver) }
                        })
                        CardNote(a.mods.joinToString(", ").let { if (it.isBlank()) "" else "Mods: $it" })
                        if (a.gear.isNotEmpty()) CardNote("Gear: " + a.gear.joinToString(", "))
                    }
                }
            }
        }
        if (g.weapons.isNotEmpty()) item { GroupHeader("Weapons", g.weapons.size, CriticalRed) }
        items(g.weapons) { w ->
            // The card says what the weapon is and what is in it; tapping it (when you can change things) opens its sheet with the clip, ammunition and accessory controls.
            val manage = canBuy && w.guid.isNotEmpty() && (w.clips.isNotEmpty() || w.allowAccessory || w.removable)
            ItemCard(CriticalRed) {
                Column(Modifier.fillMaxWidth().then(if (manage) Modifier.clickable { managing = w.guid } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardTitle(w.name, trailing = w.damage + if (w.ap.isNotBlank() && w.ap != "-") "  AP ${w.ap}" else "", hint = if (manage) "MANAGE ›" else null)
                    CardTags(buildList {
                        // What is in the gun comes first, since it decides the damage and AP shown: "Loaded: APDS ×42".
                        if (w.loadedAmmo.isNotBlank()) add("Loaded: ${ammoLabel(w.loadedAmmo)}${if (w.loadedRounds > 0) " ×${w.loadedRounds}" else ""}" to PhosphorGreen)
                        else if (w.loadedRounds > 0) add("Ammo missing ×${w.loadedRounds}" to DrainAmber)
                        else if (w.canLoad) add("Empty" to DrainAmber)
                        if (w.clips.size > 1) add("Clip ${w.clips.indexOfFirst { it.active } + 1} of ${w.clips.size}" to MutedSilver)
                        listOfNotNull(
                            w.category.takeIf { it.isNotBlank() }, w.mode.takeIf { it.isNotBlank() && it != "0" }, w.ammo.takeIf { it.isNotBlank() && it != "0" }?.let { "ammo $it" },
                            w.reach.takeIf { w.type.equals("Melee", true) && it.isNotBlank() }?.let { "reach $it" }, w.accuracy.takeIf { it.isNotBlank() }?.let { "acc $it" },
                            w.pool?.let { "pool $it" },
                            "RC ${w.rc}", w.conceal.takeIf { it != "0" }?.let { "conceal $it" },
                        ).filter { it.isNotBlank() }.forEach { add(it to MutedSilver) }
                    })
                    // The spares: how many clips are loaded and how many rounds that is, without opening the sheet.
                    if (w.clips.size > 1) CardNote("${w.clips.count { it.rounds > 0 }} of ${w.clips.size} clips loaded  ·  ${w.clips.sumOf { it.rounds }} rounds")
                    w.accessories.groupingBy { it }.eachCount().entries.joinToString(", ") { (n, c) -> if (c > 1) "$n x$c" else n }.let { if (it.isNotBlank()) CardNote("Accessories: $it") }
                }
            }
        }
        if (g.vehicles.isNotEmpty()) item { GroupHeader("Vehicles", g.vehicles.size, DrainAmber) }
        items(g.vehicles) { v ->
            // Tapping the card (when you can change things) opens the vehicle's sheet with its mods and gear.
            val manage = canBuy && v.guid.isNotEmpty()
            ItemCard(DrainAmber) {
                Column(Modifier.fillMaxWidth().then(if (manage) Modifier.clickable { managingVehicle = v.guid } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardTitle(v.name, trailing = v.category, hint = if (manage) "MANAGE ›" else null)
                    // The figures are one line of "Handling 4  Speed 5 ..."; each becomes its own tag so they wrap cleanly.
                    CardTags(v.stats.split("  ").map { it.trim() }.filter { it.isNotEmpty() }.map { it to MutedSilver })
                    if (v.mods.isNotEmpty()) CardNote("Mods: " + v.mods.joinToString(", "))
                    if (v.gearLines.isNotEmpty()) CardNote("Gear: " + v.gearLines.joinToString(", ") { it.name })
                }
                if (remove(v.guid) != null || sell(v.guid, v.name) != null) CardActions {
                    sell(v.guid, v.name)?.let { CardAction("Sell", it, accent = DrainAmber) }
                    remove(v.guid)?.let { CardAction("Remove", it, accent = CriticalRed) }
                }
            }
        }
        val (drugs, otherGear) = g.gear.partition { it.category.equals("Drugs", true) }
        if (otherGear.isNotEmpty()) item { GroupHeader("Gear", otherGear.size, Quicksilver) }
        items(otherGear) { gearCard(it) }
        if (drugs.isNotEmpty()) item { GroupHeader("Drugs", drugs.size, Quicksilver) }
        items(drugs) { gearCard(it) }
        if (armorCount + g.weapons.size + g.vehicles.size + g.gear.size == 0) item { Text("Nothing carried.", color = MutedSilver) }
    }
    if (canBuy) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalButton("Gear", { buying = "gear" }, Modifier.weight(1f))
        TerminalButton("Weapon", { buying = "weapon" }, Modifier.weight(1f))
        TerminalButton("Armor", { buying = "armor" }, Modifier.weight(1f))
    }
    if (canBuy) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 6.dp)) {
        TerminalButton("+ Vehicle or drone", { buying = "vehicle" }, Modifier.fillMaxWidth())
    }
    }
    buying?.let { BuyGearDialog(it, vm, s.nuyen, inCareer = s.career != null) { buying = null } }
    modding?.let { guid -> VehicleModDialog(guid, vm, s.nuyen) { modding = null } }
    gearingVehicle?.let { guid -> BuyGearDialog("gear", vm, s.nuyen, vehicleGuid = guid) { gearingVehicle = null } }
    warePart?.let { guid ->
        val part = g.vehicles.flatMap { it.modLines }.firstOrNull { it.guid == guid }
        if (part == null) warePart = null else DroneWareDialog(guid, part.name, part.capacityTotal - part.capacityUsed, vm, s.nuyen) { warePart = null }
    }
    attaching?.let { (kind, guid) -> AttachPartDialog(kind, guid, vm, s.nuyen) { attaching = null } }
    installing?.let { (armor, room) -> ArmorGearDialog(armor, room ?: 0.0, vm, s.nuyen) { installing = null } }
}
