package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.KeyboardType
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

@Composable
internal fun Overview(s: Sheet, vm: AppViewModel, portrait: androidx.compose.ui.graphics.ImageBitmap? = null) {
    val creation = s.karmaLedger != null
    // The number whose breakdown is open, by its key in the sheet's breakdowns.
    var explained by remember { mutableStateOf<String?>(null) }
    explained?.let { key -> s.breakdowns[key]?.let { BreakdownDialog(it) { explained = null } } }
    // A number that opens its breakdown when tapped.
    @Composable fun Tap(key: String, label: String, value: String, modifier: Modifier, accent: androidx.compose.ui.graphics.Color = Quicksilver) =
        Stat(label, value, modifier.clickable(onClickLabel = "Show how $label is made up") { explained = key }, accent)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Order is by use at the table. A character in creation works on its ledgers first (points, karma, nuyen, finishing);
        // a career character's damage track and vitals come first, and the bookkeeping (karma, nuyen, the log) sits below the numbers.
        s.points?.let { PointsSection(it) }
        s.karmaLedger?.let { KarmaSection(it, s.review) }
        s.creationBuy?.let { NuyenCard(it.ledger, vm) }
        if (s.review != null) FinishCard(s.review!!, vm)

        // Damage taken and its wound modifier (career only; the numbers below and the skill pools already include it).
        if (s.isCareer) DamageCard(s, vm)

        // The numbers needed in play, together: initiative, condition, armor.
        Section("Vitals", collapsible = true, whenFolded = "Init ${s.initiativeValue}+${s.initiativeDice}d6  Armor ${s.armor.general}  Soak ${s.soak}") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tap("Initiative", "Initiative", "${s.initiativeValue} + ${s.initiativeDice}d6", Modifier.weight(1.4f))
                    Tap("Physical", "Physical", s.physicalCM.toString(), Modifier.weight(1f), DrainAmber)
                    Tap("Stun", "Stun", s.stunCM.toString(), Modifier.weight(1f), DrainAmber)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("Armor", s.armor.general.toString(), Modifier.weight(1.4f))
                    Tap("Soak", "Soak", s.soak.toString(), Modifier.weight(1f))
                    Stat("Essence", formatEssence(s.essence), Modifier.weight(1f), if (s.essence < 6.0) DrainAmber else Quicksilver)
                }
                val extras = buildList {
                    if (s.damage.wound != 0) add("Wounds ${s.damage.wound}")
                    s.astralInitiative?.let { add("Astral ${it.value} + ${it.dice}d6") }
                    s.matrixInitiative?.let { m ->
                        if (m.sameBoth) add("Matrix ${m.cold.value} + ${m.cold.dice}d6")
                        else add("Matrix ${m.cold.value} + ${m.cold.dice}d6 cold, ${m.hot.dice}d6 hot")
                    }
                    if (s.movement.isNotEmpty()) add("Move ${s.movement}")
                    add("Overflow ${s.cmOverflow}")
                    if (s.armor.encumbrance != 0) add("Encumbrance ${s.armor.encumbrance}")
                    s.armor.byType.filter { it.second != s.armor.general }.forEach { add("${it.first} ${it.second}") }
                }
                Text(extras.joinToString("  ·  "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // An attribute this character cannot have at all (an A.I.'s physical ones: maximum 0, value 0) is left off.
        val shownAttributes = s.attributes.filterNot { it.maximum == 0 && it.total == 0 }
        Section("Attributes", collapsible = true) {
            if (creation) {
                // Two to a row, each with its own minus and plus, so the buttons are big enough to hit.
                shownAttributes.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { a -> AttributeTile(a, a.name in BUYABLE, vm, Modifier.weight(1f)) }
                        repeat(2 - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else if (s.career != null) {
                // Career: two to a row, each with the karma price of its next point.
                val karma = s.karma.toIntOrNull() ?: 0
                shownAttributes.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { a ->
                            val cost = if (a.name in BUYABLE) s.career!!.attributeCosts[a.name] else null
                            Row(Modifier.weight(1f).background(SlateHigh).border(1.dp, TerminalGrid), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(a.total.toString(), style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono), color = Quicksilver)
                                    Text(a.name + if (a.maximum > 0) " /${a.maximum}" else "", style = MaterialTheme.typography.labelSmall, color = MutedSilver, maxLines = 1)
                                }
                                if (a.name in BUYABLE) UpgradeButton(cost, karma) { vm.improveAttribute(a.name) }
                            }
                        }
                        repeat(2 - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                // Four to a row reads well on a phone held upright.
                shownAttributes.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { a -> Stat(a.name, a.total.toString(), Modifier.weight(1f)) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Section("Limits", collapsible = true, whenFolded = "${s.limits.physical} / ${s.limits.mental} / ${s.limits.social} / ${s.limits.astral}") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tap("Limit Physical", "Physical", s.limits.physical.toString(), Modifier.weight(1f))
                Tap("Limit Mental", "Mental", s.limits.mental.toString(), Modifier.weight(1f))
                Tap("Limit Social", "Social", s.limits.social.toString(), Modifier.weight(1f))
                Stat("Astral", s.limits.astral.toString(), Modifier.weight(1f))
            }
            // Modifiers that only apply under a condition: listed, and not part of the numbers above.
            listOf("Physical", "Mental", "Social").forEach { limit ->
                val notes = s.limitNotes.filter { it.limit == limit }
                if (notes.isNotEmpty()) {
                    Text(limit.uppercase(), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                    notes.forEach { Text(it.fullName, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }

        Section("Dice pools", collapsible = true, startExpanded = false) {
            s.pools.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f))
                    Text(value.toString(), fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Lift / carry", Modifier.weight(1f))
                Text("${s.liftWeight} kg / ${s.carryWeight} kg", fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            }
        }
        CareerCard(s, vm)
        // The portrait, folded away until asked for so it does not push the numbers down the screen.
        portrait?.let {
            Section("Portrait", collapsible = true, startExpanded = false) {
                androidx.compose.foundation.Image(
                    it, contentDescription = "Portrait of ${s.name}", contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                )
            }
        }
    }
}

/** One attribute in creation: a cell with the value large between a minus and a plus, the name and its maximum under it. */
@Composable
private fun AttributeTile(a: Sheet.AttributeLine, buyable: Boolean, vm: AppViewModel, modifier: Modifier = Modifier) {
    Row(modifier.background(SlateHigh).border(1.dp, TerminalGrid), verticalAlignment = Alignment.CenterVertically) {
        if (buyable) StepButton("−", 48) { vm.changeAttribute(a.name, -1) } else Spacer(Modifier.size(48.dp))
        Column(Modifier.weight(1f).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                a.total.toString(), style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                color = if (buyable) PhosphorGreen else Quicksilver,
            )
            Text(
                a.name + if (a.maximum > 0) " /${a.maximum}" else "",
                style = MaterialTheme.typography.labelSmall, color = MutedSilver, maxLines = 1,
            )
        }
        if (buyable) StepButton("+", 48) { vm.changeAttribute(a.name, 1) } else Spacer(Modifier.size(48.dp))
    }
}

/** The free points of a Priority or Sum-to-Ten character: what is left to spend in each pool. */
@Composable
private fun PointsSection(p: chummer.core.engine.PointsLedger) {
    Section("Points", collapsible = true, summary = "attributes ${p.attributes.left}  skills ${p.skills.left}") {
        listOf(
            "Attributes" to p.attributes, "Special attributes" to p.special, "Skills" to p.skills, "Skill groups" to p.groups,
        ).forEach { (label, pool) ->
            if (pool.total > 0 || pool.used > 0) Row2(label, "${pool.left} left of ${pool.total}")
        }
        Text("Raising a rating spends a free point while there is one, then karma.", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
    }
}

/** Where the karma of a character in creation has gone. */
@Composable
private fun KarmaSection(l: chummer.core.engine.KarmaLedger, review: chummer.core.engine.CreationReview?) {
    Section("Karma", collapsible = true, startExpanded = false, summary = "${l.remaining} of ${l.budget}" + if (review?.warnings?.isNotEmpty() == true) " ⚠" else "") {
        Row2("Metatype", (-l.metatype).toString())
        Row2("Attributes", (-l.attributes).toString())
        Row2("Skills", (-l.skills).toString())
        Row2("Qualities", (-l.qualities).toString())
        Row2("  positive / negative", "${l.positiveQualities}/${l.qualityLimit}  ${l.negativeQualities}/${l.qualityLimit}")
        // Every other kind of spending the ledger counts, shown when there is any, so the rows add up to what is left.
        listOf(
            "Skill groups" to l.skillGroups, "Knowledge" to l.knowledge, "Contacts" to l.contacts, "Spells" to l.spells,
            "Complex forms" to l.complexForms, "A.I. programs" to l.aiPrograms, "Martial arts" to l.martialArts, "Foci" to l.foci,
            "Initiation" to l.initiation, "Critter powers" to l.critterPowers, "Nuyen" to l.nuyen,
        ).forEach { (label, amount) -> if (amount != 0) Row2(label, (-amount).toString()) }
        review?.warnings?.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
        if (review != null) {
            Text(
                if (review.canFinish) "Nothing stops finishing, as far as the checks ported so far go." else "Not ready to finish.",
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                "Chummer's other creation checks are not ported yet: ${review.notChecked.joinToString()}.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The attributes that can be bought with karma in creation. */
private val BUYABLE = setOf("BOD", "AGI", "REA", "STR", "CHA", "INT", "LOG", "WIL", "EDG", "MAG", "RES", "DEP")

/** The step that ends creation: shows what carries over, asks for the starting nuyen roll, and confirms. */
@Composable
private fun FinishCard(review: chummer.core.engine.CreationReview, vm: AppViewModel) {
    var asking by remember { mutableStateOf(false) }
    var roll by remember { mutableStateOf("") }
    TerminalButton(
        if (review.canFinish) "Finish creation" else "Cannot finish yet", { asking = true },
        Modifier.fillMaxWidth(), filled = review.canFinish, enabled = review.canFinish,
    )
    if (asking) {
        val plan = vm.finishPlan()
        val dice = roll.toIntOrNull()
        TerminalSheet("Finish creation", onDismiss = { asking = false }) { close ->
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (plan != null) {
                    TelemetryStrip(listOf("KARMA KEPT" to "${plan.karmaKept}", "LOST" to "${plan.karmaLost}"), accent = if (plan.karmaLost > 0) DrainAmber else PhosphorGreen)
                    if (plan.nuyenLost > 0) Text("Nuyen lost beyond the carry-over: ${plan.nuyenLost}", color = MaterialTheme.colorScheme.error)
                    if (plan.addsStreetLifestyle) Text("A Street lifestyle is added. Roll 1D6 for the starting nuyen (× 20 ¥).", style = MaterialTheme.typography.bodySmall)
                }
                review.warnings.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall, color = DrainAmber) }
                TerminalField(roll, { roll = it.filter(Char::isDigit).take(1) }, "die roll (1-6)", keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                Text("This cannot be undone from the app; a backup of the creation file is kept.", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TerminalButton("Cancel", close, Modifier.weight(1f))
                    TerminalButton("Finish", { close(); vm.finishCreation(dice!! * 20) }, Modifier.weight(1f), filled = true, enabled = dice != null && dice in 1..6)
                }
            }
        }
    }
}

/** The two condition monitors as rows of boxes with a minus and plus, the wound modifier they cause, and a button to clear it all. */
@Composable
private fun DamageCard(s: Sheet, vm: AppViewModel) {
    val d = s.damage
    Section("Damage", collapsible = true, whenFolded = "P ${d.physical}/${d.physicalMax}" + if (d.stunMax > 0) "  S ${d.stun}/${d.stunMax}" else "") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DamageTrack("Physical", d.physical, d.physicalMax, d.overflowMax, d.threshold) { vm.changeDamage("physical", it) }
            if (d.stunMax > 0)             DamageTrack("Stun", d.stun, d.stunMax, 0, d.threshold) { vm.changeDamage("stun", it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (d.wound == 0) "No wound penalty" else "Wound modifier ${d.wound}\n(1 die per ${d.threshold} boxes)",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = if (d.wound == 0) MutedSilver else DrainAmber,
                )
                TerminalButton("Heal all", { vm.healAll() }, enabled = d.physical + d.stun > 0)
            }
            if (d.physicalRecovery != null && d.stunRecovery != null) Text(
                "Natural recovery pools:  physical ${d.physicalRecovery}  ·  stun ${d.stunRecovery}",
                style = MaterialTheme.typography.labelSmall, color = MutedSilver,
            )
        }
    }
}

@Composable
private fun DamageTrack(label: String, filled: Int, size: Int, overflow: Int, threshold: Int, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", 48) { change(-1) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                label.uppercase() + "  $filled / $size" + if (overflow > 0) "  (+$overflow overflow)" else "",
                style = MaterialTheme.typography.labelSmall, color = MutedSilver,
            )
            Row(Modifier.fillMaxWidth()) {
                val total = size + overflow
                repeat(total) { i ->
                    Box(
                        Modifier.weight(1f).height(16.dp)
                            .background(if (i < filled) DrainAmber else SlateHigh)
                            .border(1.dp, if (i >= size) MutedSilver else TerminalGrid),
                    )
                    if ((i + 1) % threshold == 0 && i != total - 1) Spacer(Modifier.width(4.dp)) else if (i != total - 1) Spacer(Modifier.width(1.dp))
                }
            }
        }
        StepButton("+", 48) { change(1) }
    }
}

/** The parts a number is made up of, one per line, with the total at the foot. */
@Composable
private fun BreakdownDialog(b: chummer.core.engine.DerivedStats.Breakdown, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(b.title) },
        text = {
            Column {
                b.lines.forEach { Row2(it.label, it.value) }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row2("Total", b.total.toString(), bold = true)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
