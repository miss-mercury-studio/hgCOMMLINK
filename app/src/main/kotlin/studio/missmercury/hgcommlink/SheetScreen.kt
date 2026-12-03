package studio.missmercury.hgcommlink

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.KeyboardType
import studio.missmercury.hgcommlink.ui.*
import chummer.core.engine.Sheet

/** The character sheet: calculated numbers on three tabs. Read-only. */
@Composable
fun SheetScreen(open: OpenCharacter, vm: AppViewModel) {
    val sheet = open.sheet
    // The tab is remembered by name: tabs can appear (Magic) and the numbers would then point at the wrong one.
    // It is also kept on disk, so a launch after the app was dropped in the background comes back to the same tab.
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val last = remember { LastScreen(appContext) }
    var tabName by rememberSaveable(open.file.id) { mutableStateOf(last.tab(open.file.id)) }
    Column(Modifier.fillMaxSize()) {
        when {
            sheet == null && open.sheetError == null -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("This takes several seconds the first time, and again whenever custom data changes.", style = MaterialTheme.typography.bodySmall, color = MutedSilver)
                TerminalLoader(LoadLines.character, real = LoadLog.data.lines)
            }
            sheet == null -> Text(
                "Could not calculate this character: ${open.sheetError}",
                Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error,
            )
            else -> {
                Header(sheet, open.warning)
                // The portrait is decoded off the main thread, once per character.
                val portrait by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, open.file.id) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { open.character.mainMugshot()?.let { decodePortrait(it, 480) } }
                }
                // The Magic tab appears once the character has magic switched on (for example with the Magician quality).
                val tabs = buildList {
                    add("Overview" to "STATS"); add("Skills" to "SKILL")
                    if (sheet.magic != null || sheet.powers != null) add("Magic" to "MAGIC")
                    if (sheet.complexForms != null) add("Resonance" to "MATRIX")
                    add("Gear" to "GEAR"); if (!sheet.isAI || sheet.sections.ware.isNotEmpty()) add("Ware" to "WARE"); add("Life" to "LIFE"); add("Qualities" to "QUAL")
                }
                val current = if (tabs.any { it.first == tabName }) tabName else "Overview"
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (current) {
                        "Overview" -> Overview(sheet, vm, portrait)
                        "Skills" -> Skills(sheet, vm)
                        "Magic" -> Magic(sheet, vm)
                        "Resonance" -> Resonance(sheet, vm)
                        "Gear" -> Gear(sheet.sections, sheet, vm)
                        "Ware" -> Ware(sheet.sections, sheet.essence, sheet, vm)
                        "Life" -> Life(sheet.sections, sheet, vm)
                        else -> Qualities(sheet, vm)
                    }
                    // Soft edges where the scrolling content passes under the header and the tab bar, instead of a hard cut.
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(14.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Obsidian, Color.Transparent))))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(14.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Obsidian))))
                }
                BottomNav(tabs, current) { tabName = it; last.setTab(open.file.id, it) }
            }
        }
    }
}

/** A small "sell" link under an item in career. */
@Composable
private fun SellLink(onClick: () -> Unit) {
    Text("sell", Modifier.clickable(onClick = onClick).padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = DrainAmber)
}

/** The share of an item's price to take when selling it. */
@Composable
internal fun SellSheet(name: String, onSell: (Double) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    // Chummer's Sell Item box starts at 50 percent and takes anything from 0 to 9999.99, so this does too.
    var text by remember { mutableStateOf("50") }
    val percent = text.toDoubleOrNull()?.takeIf { it in 0.0..chummer.core.engine.CareerAdvancement.MAX_SELL_PERCENT }
    fun step(by: Double) {
        val now = (text.toDoubleOrNull() ?: 0.0) + by
        val clamped = now.coerceIn(0.0, chummer.core.engine.CareerAdvancement.MAX_SELL_PERCENT)
        text = if (clamped == Math.rint(clamped)) clamped.toLong().toString() else "%.2f".format(java.util.Locale.ROOT, clamped).trimEnd('0').trimEnd('.')
    }
    TerminalSheet("Sell $name", onDismiss) { close ->
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Take a share of what it is worth, with whatever is fitted to it, or remove it for nothing (free or included items). Neither can be undone from the log.", style = MaterialTheme.typography.bodySmall, color = MutedSilver)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("// PERCENT", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = PhosphorGreen)
                StepButton("−", 48) { step(-5.0) }
                TerminalField(text, { v -> text = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "percent", modifier = Modifier.width(110.dp), keyboardType = KeyboardType.Number)
                StepButton("+", 48) { step(5.0) }
            }
            TerminalButton(
                if (percent == null) "Sell" else "Sell at ${text.trimEnd('.')}%", { close(); onSell(percent!!) }, Modifier.fillMaxWidth(),
                accent = DrainAmber, filled = true, enabled = percent != null,
            )
            TerminalButton("Remove, no nuyen", { close(); onRemove() }, Modifier.fillMaxWidth(), accent = CriticalRed)
            TerminalButton("Cancel", close, Modifier.fillMaxWidth())
        }
    }
}

/** A small "remove" link under an item bought in creation (career uses undo from the log). */
@Composable
internal fun RemoveLink(onClick: () -> Unit) {
    Text("× remove", Modifier.clickable(onClick = onClick).padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = CriticalRed.copy(alpha = 0.85f))
}

/** Section tabs along the bottom edge, where the thumb rests; the chosen one in inverse video. */
@Composable
private fun BottomNav(tabs: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    // Each tab gets an equal share of the width, but never less than its label needs: with many tabs, a narrow phone or a large
    // font the bar scrolls sideways instead of cutting labels off.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().background(MercurySlate).border(1.dp, TerminalGrid)) {
        val share = maxWidth / tabs.size
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            tabs.forEach { (key, label) ->
                val on = key == current
                Box(
                    Modifier.widthIn(min = share).heightIn(min = 52.dp).background(if (on) PhosphorGreen else Color.Transparent).clickable { onPick(key) }
                        .padding(horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, color = if (on) Obsidian else MutedSilver)
                }
            }
        }
    }
}

/** A button pinned under a scrolling list, within thumb reach, instead of the first row of the list. */
@Composable
internal fun PinnedAction(label: String, onClick: () -> Unit) {
    TerminalButton(label, onClick, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable
private fun Header(s: Sheet, warning: String?) {
    var showWarning by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val l = s.karmaLedger
            TelemetryStrip(
                listOfNotNull(
                    "" to (s.metatype.takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty() + if (s.isCareer) "CAREER" else "CREATION"),
                    s.nuyen.takeIf { it.isNotBlank() }?.let { "¥" to (it.toDoubleOrNull()?.let(::formatNuyen) ?: it) },
                    if (l != null) "KARMA" to "${l.remaining}" else s.karma.takeIf { it.isNotBlank() }?.let { "KARMA" to it },
                ),
                accent = if (l != null && l.remaining < 0) CriticalRed else PhosphorGreen,
            )
        }
        s.review?.problems?.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
        // Every warning (desktop Chummer problems, unverified game data) sits in one block: a line each until tapped, then all in full.
        val warnings = s.desktopProblems + listOfNotNull(warning)
        if (warnings.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clickable { showWarning = !showWarning }.padding(vertical = 2.dp)) {
                warnings.forEach {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⚠", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        Text(
                            it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error,
                            maxLines = if (showWarning) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

internal fun formatEssence(e: Double) = String.format(java.util.Locale.ROOT, "%.2f", e)

@Composable
internal fun Section(
    title: String, collapsible: Boolean = false, startExpanded: Boolean = true, summary: String? = null,
    /** A short readout shown beside the title only while the card is folded, so the key numbers stay in view. */
    whenFolded: String? = null,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(startExpanded) }
    TerminalCard(
        title, trailing = if (collapsible && !expanded) whenFolded ?: summary else summary,
        collapsed = if (collapsible) !expanded else null,
        onToggle = if (collapsible) ({ expanded = !expanded }) else null,
    ) { content() }
}

/** A labelled number in a cell. */
@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier, accent: androidx.compose.ui.graphics.Color = Quicksilver) =
    StatCell(label, value, modifier, accent)

/** The dice pool in a small box at the end of a row: lit when there is a rating behind it. */
@Composable
internal fun PoolBox(text: String, lit: Boolean) {
    Box(
        Modifier.padding(start = 6.dp).size(width = 48.dp, height = 38.dp).background(SlateHigh)
            .border(1.dp, if (lit) PhosphorGreen.copy(alpha = 0.55f) else TerminalGrid),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, shadow = if (lit) androidx.compose.ui.graphics.Shadow(PhosphorGreen.copy(alpha = 0.4f), blurRadius = 10f) else null),
            color = if (lit) PhosphorGreen else MutedSilver,
        )
    }
}

/** A rating as a row of small squares, filled up to the rating. */
@Composable
internal fun Pips(rating: Int, max: Int) {
    val n = maxOf(rating, minOf(max, 12)).coerceAtLeast(1)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i -> Box(Modifier.size(6.dp).background(if (i < rating) PhosphorGreen else TerminalGrid)) }
    }
}

@Composable
internal fun SubHeader(text: String) {
    Text("// ${text.uppercase().replace(' ', '_')}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
internal fun Row2(left: String, right: String, bold: Boolean = false) {
    // The name takes the spare width and wraps; the value keeps its own width and always has a gap before it.
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(left, Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else null)
        if (right.isNotBlank()) Text(right, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

@Composable
internal fun Small(text: String) {
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

class PickItem(val id: String, val title: String, val subtitle: String, val group: String = "", val warn: Boolean = false)

/**
 * A searchable list in a tall bottom sheet. Category filters on top (when the items have groups), the list in the middle,
 * the search prompt at the bottom where the thumb is. Picking closes the sheet unless [keepOpenFor] says otherwise.
 */
@Composable
internal fun PickerSheet(
    title: String, items: List<PickItem>, onPick: (String) -> Unit,
    note: String? = null, header: (@Composable ColumnScope.() -> Unit)? = null, keepOpenFor: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    val groups = remember(items) { listOf("All") + items.map { it.group }.filter { it.isNotBlank() }.distinct() }
    val shown = remember(query, group, items) {
        val q = query.trim().lowercase()
        items.filter { (group == "All" || it.group == group) && (q.isEmpty() || it.title.lowercase().contains(q)) }
    }
    TerminalSheet(title, onDismiss, tall = true) { close ->
        header?.invoke(this)
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MutedSilver, modifier = Modifier.padding(vertical = 6.dp)) }
        if (groups.size > 2) ChipRow(groups, group, { group = it }, Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { it ->
                Column(Modifier.fillMaxWidth().clickable { onPick(it.id); if (!keepOpenFor(it.id)) close() }) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.Center) {
                        Text(it.title)
                        Text(it.subtitle, style = MaterialTheme.typography.labelSmall, color = if (it.warn) DrainAmber else MutedSilver)
                    }
                    Hairline(color = TerminalGrid.copy(alpha = 0.6f))
                }
            }
            if (shown.isEmpty()) item { Text("No match.", Modifier.padding(vertical = 16.dp), color = MutedSilver) }
        }
        TerminalField(query, { query = it }, "search (${shown.size})", Modifier.padding(top = 8.dp).imePadding())
    }
}
