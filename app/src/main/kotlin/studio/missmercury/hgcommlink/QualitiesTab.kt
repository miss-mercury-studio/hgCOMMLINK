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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import chummer.core.engine.QualityOption
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

@Composable
internal fun Qualities(s: Sheet, vm: AppViewModel) {
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Sheet.QualityLine?>(null) }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val positive = s.qualities.filter { it.positive }
        val negative = s.qualities.filter { !it.positive }
        s.karmaLedger?.let { l -> item { Text("Positive ${l.positiveQualities}/${l.qualityLimit} karma    Negative ${l.negativeQualities}/${l.qualityLimit} karma", style = MaterialTheme.typography.bodySmall) } }
        item { SubHeader("Positive") }
        items(positive, key = { it.guid }) { QualityRow(it) { removing = it } }
        item { SubHeader("Negative") }
        items(negative, key = { it.guid }) { QualityRow(it) { removing = it } }
        if (s.mentors.isNotEmpty()) {
            item { SubHeader("Mentor spirit or paragon") }
            items(s.mentors, key = { it.guid }) { m ->
                Column(Modifier.fillMaxWidth()) {
                    Text(m.name + if (m.paragon) " (paragon)" else "", fontWeight = FontWeight.Bold)
                    Small(m.advantage)
                    Small("Disadvantage: " + m.disadvantage)
                    if (!m.paragon) ChoiceChips("Mentor's Mask", listOf("n" to "No", "y" to "Yes"), if (m.mask) "y" else "n", { vm.setMentorMask(m.guid, it == "y") })
                    for (set in m.sets) ChoiceChips(if (set.set == 1) "Advantage choice" else "Second choice", listOf("" to "None") + set.options.map { it to it }, set.chosen, { vm.chooseMentor(m.guid, set.set, it) })
                }
            }
        }
    }
    PinnedAction("+ Add quality") { adding = true }
    }
    if (adding) AddQualityDialog(vm, onDismiss = { adding = false })
    removing?.let { q ->
        ConfirmSheet(
            "Remove ${q.name}?", "The improvements it gave this character are removed too." + (s.career?.qualityRemoval?.get(q.guid)?.takeIf { it > 0 }?.let { " Buying it off costs $it karma." } ?: "") + " A copy of the file is kept in the app's backups folder.",
            "Remove", onConfirm = { vm.removeQuality(q.guid) }, onDismiss = { removing = null }, danger = true,
        )
    }
}

@Composable
private fun QualityRow(q: Sheet.QualityLine, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (q.extra.isBlank()) q.name else "${q.name} (${q.extra})", Modifier.weight(1f).padding(vertical = 8.dp))
        StepButton("×", 44, CriticalRed.copy(alpha = 0.85f), onRemove)
    }
}

/** Pick a quality from the game data. Prerequisites and karma limits are not checked yet. */
@Composable
private fun AddQualityDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val options = remember { vm.qualityOptions() }
    val coster = remember { vm.careerQualityCoster() }
    val items = remember {
        options.map { o ->
            val careerCost = coster(o.id)
            PickItem(
                o.id, o.name,
                listOfNotNull(o.category, if (careerCost != null) "costs $careerCost karma" else "${o.karma} karma", if (o.unsupported.isNotEmpty()) "some bonuses not applied yet: " + o.unsupported.joinToString() else null).joinToString("  ·  "),
                o.category, warn = o.unsupported.isNotEmpty(),
            )
        }
    }
    var needsText by remember { mutableStateOf<QualityOption?>(null) }
    var text by remember { mutableStateOf("") }
    PickerSheet(
        "Add quality", items,
        onPick = { id ->
            val o = options.first { it.id == id }
            if (o.needsText) { needsText = o; text = "" } else vm.addQuality(id)
        },
        note = if (vm.open?.sheet?.isCareer == true) "Costs karma now. Common prerequisites are checked when you pick." else "Common prerequisites and the karma limits are checked when you pick.",
        keepOpenFor = { id -> options.first { it.id == id }.needsText },
        onDismiss = onDismiss,
    )
    needsText?.takeIf { it.choices.isNotEmpty() }?.let { o ->
        // The data knows what can be chosen: pick from the list.
        PickerSheet(o.name, o.choices.map { PickItem(it, it, "") }, onPick = { vm.addQuality(o.id, it); needsText = null; onDismiss() }, note = "Choose one.", onDismiss = { needsText = null })
    }
    needsText?.takeIf { it.choices.isEmpty() }?.let { o ->
        TerminalSheet(o.name, onDismiss = { needsText = null }) { close ->
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This quality asks for a name or a group.", style = MaterialTheme.typography.bodySmall, color = MutedSilver)
                TerminalField(text, { text = it }, "name, group...")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TerminalButton("Cancel", close, Modifier.weight(1f))
                    TerminalButton("Add", { vm.addQuality(o.id, text.trim()); needsText = null; onDismiss() }, Modifier.weight(1f), filled = true, enabled = text.isNotBlank())
                }
            }
        }
    }
}
