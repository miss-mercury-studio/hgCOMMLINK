package studio.missmercury.hgcommlink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import chummer.core.engine.SheetSections.WareLine
import chummer.core.engine.WareEditInfo
import chummer.core.engine.WareUpgrade
import studio.missmercury.hgcommlink.ui.*

/** What a ware sheet can do with the item; a null action is not offered (the character cannot do it now). */
internal class WareActions(
    val edit: WareEditInfo?,
    val upgrade: WareUpgrade?,
    /** Capacity left for plug-ins, or null when the item takes none. */
    val capacityLeft: Double?,
    val onUpgrade: (() -> Unit)?,
    val onPlug: (() -> Unit)?,
    /** Fit gear into the item (a deck in an implanted Cyberdeck), or null when it holds none or the character cannot buy now. */
    val onFitGear: (() -> Unit)?,
    val onSell: (() -> Unit)?,
    val onRemove: (() -> Unit)?,
)

/**
 * An installed cyberware or bioware item in a bottom sheet, as the gear, weapon and armor sheets work: its grade, rating and essence, changing
 * grade and rating (creation), upgrading it a grade (career), the plug-ins in it (each opens its own sheet, and can be sold or removed from its
 * card) and adding one, the gear fitted in it (switched on and off, sold or removed, and more added), and selling or removing the item.
 * [sell] and [remove] give the action for taking one part away (null when not offered), as the gear sheet does. The sheet follows [w], so each
 * change shows at once.
 */
@Composable
internal fun WareSheet(
    w: WareLine, accent: Color, actions: (WareLine) -> WareActions, sell: (String, String) -> (() -> Unit)?, remove: (String) -> (() -> Unit)?,
    vm: AppViewModel, nuyen: String, onOpenPart: (String) -> Unit, onDismiss: () -> Unit,
) {
    val a = actions(w)
    TerminalSheet(w.name, onDismiss, accent = accent, tall = true) { close ->
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TelemetryStrip(listOfNotNull(
                "ESSENCE" to formatEssence(w.essence),
                w.grade.takeIf { it.isNotBlank() }?.let { "GRADE" to it },
                w.rating.takeIf { it > 0 }?.let { "RATING" to it.toString() },
                a.capacityLeft?.let { "ROOM" to "%.0f".format(java.util.Locale.ROOT, it) },
            ), accent = accent)

            a.edit?.let { info -> WareEditSection(w, info, vm, nuyen) }

            a.upgrade?.let { up ->
                GroupHeader("Upgrade", 1, PhosphorGreen)
                CardNote("One grade up, for the difference in price.")
                CardActions { CardAction("Upgrade to ${up.to}  ¥${formatNuyen(up.cost)}", { a.onUpgrade?.invoke() }, accent = PhosphorGreen, enabled = up.affordable && a.onUpgrade != null) }
            }

            if (a.capacityLeft != null || w.children.isNotEmpty()) {
                GroupHeader("Plug-ins", w.children.size, accent)
                if (w.children.isEmpty()) CardNote("Nothing plugged in.")
                w.children.forEach { c ->
                    val open = c.guid.isNotEmpty()
                    ItemCard(accent, compact = true) {
                        Column(Modifier.fillMaxWidth().then(if (open) Modifier.clickable { onOpenPart(c.guid) } else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CardTitle(c.name, trailing = wareEssence(c), hint = if (open) "MANAGE ›" else null)
                            CardTags(wareTags(c))
                        }
                        val sold = sell(c.guid, c.name)
                        val gone = remove(c.guid)
                        if (sold != null || gone != null) CardActions {
                            sold?.let { CardAction("Sell", { it() }, accent = DrainAmber) }
                            gone?.let { CardAction("Remove", { it() }, accent = CriticalRed) }
                        }
                    }
                }
                a.capacityLeft?.let { left ->
                    CardActions {
                        CardAction(
                            if (left > 0) "+ Plug-in  (${"%.0f".format(java.util.Locale.ROOT, left)} left)" else "Plug-ins full", { a.onPlug?.invoke() },
                            accent = Quicksilver, enabled = left > 0 && a.onPlug != null,
                        )
                    }
                }
            }

            if (w.takesGear || w.gears.isNotEmpty()) {
                GroupHeader("Gear in it", w.gears.size, Quicksilver)
                if (w.gears.isEmpty()) CardNote("Nothing fitted.")
                w.gears.forEach { p ->
                    ItemCard(if (p.equipped) Quicksilver else MutedSilver, compact = true) {
                        CardTitle(if (p.extra.isBlank()) p.name else "${p.name} (${p.extra})", trailing = if (p.quantity != "1") "x${p.quantity}" else null, bold = true)
                        CardTags(buildList {
                            if (p.rating > 0) add("Rating ${p.rating}" to MutedSilver)
                            p.matrix.split("  ").filter { it.isNotBlank() }.forEach { add(it to MutedSilver) }
                            if (!p.equipped) add("Off" to DrainAmber)
                            if (p.active) add("Active commlink" to PhosphorGreen)
                        })
                        val sold = sell(p.guid, p.name)
                        val gone = remove(p.guid)
                        if (p.guid.isNotEmpty()) CardActions {
                            CardAction(if (p.equipped) "Switch off" else "Switch on", { vm.setGearEquipped(p.guid, !p.equipped) }, accent = Quicksilver)
                            if (p.commlink) CardAction(if (p.active) "Not active" else "Make active", { vm.setActiveCommlink(p.guid, !p.active) }, accent = Quicksilver)
                            sold?.let { CardAction("Sell", { it() }, accent = DrainAmber) }
                            gone?.let { CardAction("Remove", { it() }, accent = CriticalRed) }
                        }
                    }
                }
                a.onFitGear?.let { fit -> CardActions { CardAction("+ Gear", { fit() }, accent = PhosphorGreen) } }
            }

            if (a.onSell != null || a.onRemove != null) {
                GroupHeader("Get rid of it", 1, DrainAmber)
                CardActions {
                    a.onSell?.let { CardAction("Sell", { it() }, accent = DrainAmber) }
                    a.onRemove?.let { CardAction("Remove", { it() }, accent = CriticalRed) }
                }
            }
        }
        TerminalButton("Done", close, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

/**
 * Change the grade and rating of the item in creation. Shows what it would cost and the essence it would use before and after, and what you
 * have; Apply is dimmed when nothing changed, the change is not allowed or it cannot be paid.
 */
@Composable
private fun WareEditSection(w: WareLine, info: WareEditInfo, vm: AppViewModel, nuyen: String) {
    val grades = remember(w.isBioware) { vm.wareGrades(w.isBioware) }
    // The choices start from what the item is now, and start over after a change is applied.
    var grade by remember(w.guid, info) { mutableStateOf(info.grade) }
    var rating by remember(w.guid, info) { mutableStateOf(info.rating) }
    val rated = info.maxRating > 0
    val canChoose = info.gradeEditable && grades.size > 1
    if (!canChoose && !rated) return
    val preview = vm.wareEditPreview(w.guid, grade, if (rated) rating else null)
    val changed = grade != info.grade || (rated && rating != info.rating)
    GroupHeader("Grade and rating", 1, PhosphorGreen)
    if (canChoose) ChoiceChips("Grade", grades.map { it to it }, grade, { grade = it })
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
    TerminalButton("Apply", { vm.editWare(w.guid, grade, if (rated) rating else null) }, Modifier.fillMaxWidth(), filled = true, enabled = changed && preview != null && preview.problem == null)
}
