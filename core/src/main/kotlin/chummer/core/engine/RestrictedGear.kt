package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.GameData
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.w3c.dom.Element

/**
 * Items over the availability limit, and the Restricted Gear allowance that covers some of them, as Chummer's creation check
 * works it out (`CheckRestrictedGear` on gear, weapons, armor and ware).
 *
 *  - The quality gives slots: an availability cap (its value) and a number of items (its rating). Slots of the same cap add up.
 *  - There is no marking of items. Each item over the limit takes one slot, gear one per piece, from the lowest cap that is at
 *    least as high as the item's availability; an item no slot fits counts against the character.
 *  - An item's availability is its own plus that of its children whose availability starts with "+" or "-" (they raise the host's
 *    number and are not items of their own). A child with a plain availability is an item of its own and needs a slot of its own.
 *    So a host bought with a slot can have restricted children, each using another slot, or "+" children, which only have to
 *    keep the host's total under the cap. Parts that come included with their host count for nothing.
 */
internal object RestrictedGear {
    /** [over] are the items nothing covers, [used] those using a slot, [remaining] the slots still free by cap. */
    class Result(val over: List<String>, val used: List<String>, val remaining: Map<Int, Int>)

    /** An item's availability: [total] with its "+" children, and whether it is itself a "+" that goes into its host's total instead. */
    private class Avail(val total: Int, val addsToHost: Boolean)

    /** The slots the character has: availability cap to number of items. */
    fun slots(c: CharacterFile): MutableMap<Int, Int> {
        val out = HashMap<Int, Int>()
        for (i in ImprovementSet(Improvement.parseAll(c.root), isCareer = false).matching("RestrictedGear")) {
            val cap = standardRound(i.value)
            val n = standardRound(i.rating)
            if (n > 0) out[cap] = (out[cap] ?: 0) + n
        }
        return out
    }

    /** The lowest cap at least [number] in [slots] that still has [qty] free, or null. */
    fun slotFor(slots: Map<Int, Int>, number: Int, qty: Int = 1): Int? =
        slots.filter { it.key >= number && it.value >= qty }.keys.minOrNull()

    /** Whether a new item with availability [number] (of [qty] pieces) can still use a slot, on top of what the character carries. */
    fun canTake(c: CharacterFile, settings: CharacterSettings, data: GameData, number: Int, qty: Int = 1): Boolean =
        slotFor(check(c, settings, data).remaining, number, qty) != null

    fun check(c: CharacterFile, settings: CharacterSettings, data: GameData): Result {
        val limit = settings.int("availability", 12)
        val slots = slots(c)
        val over = ArrayList<String>()
        val used = ArrayList<String>()
        val pack = data as? chummer.core.DataPack

        fun name(e: Element) = e.text("name")?.trim().orEmpty()

        fun avail(e: Element, extra: Int = 0, kids: List<Element> = emptyList(), kidAvail: (Element) -> Avail? = { null }): Avail? {
            val raw = e.text("avail").orEmpty().trim()
            val rating = e.text("rating")?.trim()?.toIntOrNull() ?: 0
            val v = Availability.parse(raw, rating, e.text("minrating")?.trim()?.toIntOrNull() ?: 0) ?: return null
            val adds = raw.startsWith("+") || raw.startsWith("-")
            var total = v.number + (if (adds) 0 else extra)
            for (k in kids) kidAvail(k)?.takeIf { it.addsToHost }?.let { total += it.total }
            return Avail(maxOf(total, 0), adds)
        }

        /** Put one item (of [qty] pieces) over the slots, or onto the list of those nothing covers. */
        fun place(e: Element, a: Avail, qty: Int) {
            if (a.addsToHost || a.total <= limit) return
            var uncovered = qty
            val cap = slots.keys.filter { it >= a.total }.minOrNull()
            if (cap != null) {
                val free = slots.getValue(cap)
                val take = minOf(free, qty)
                if (take >= free) slots.remove(cap) else slots[cap] = free - take
                uncovered -= take
                if (take > 0) used += name(e) + if (qty > 1) " x$take" else ""
            }
            if (uncovered > 0) over += "${name(e)}${if (qty > 1) " x$uncovered" else ""} has availability ${a.total} (limit $limit)"
        }

        fun gearOf(parent: Element, container: String): List<Element> = parent.child(container)?.children("gear").orEmpty()
        fun included(e: Element) = e.text("includedinparent")?.trim().equals("True", true)

        fun gearAvail(g: Element): Avail? = avail(g, kids = gearOf(g, "children").filterNot(::included)) { gearAvail(it) }

        fun gear(g: Element) {
            if (included(g)) return
            gearAvail(g)?.let { place(g, it, standardRound(g.text("qty")?.trim()?.toDoubleOrNull() ?: 1.0).coerceAtLeast(1)) }
            for (ch in gearOf(g, "children")) gear(ch)
        }

        for (g in c.root.child("gears")?.children("gear").orEmpty()) gear(g)

        for (w in c.root.child("weapons")?.children("weapon").orEmpty()) {
            val accessories = w.child("accessories")?.children("accessory").orEmpty().filter { it.text("included")?.trim() != "True" }
            avail(w, kids = accessories) { avail(it) }?.let { place(w, it, 1) }
            for (a in accessories) { avail(a)?.let { place(a, it, 1) }; for (g in gearOf(a, "gears")) gear(g) }
        }

        for (a in c.root.child("armors")?.children("armor").orEmpty()) {
            val mods = a.child("armormods")?.children("armormod").orEmpty().filter { it.text("included")?.trim() != "True" }
            val gears = gearOf(a, "gears").filterNot(::included)
            avail(a, kids = mods + gears) { if (it.tagName == "gear") gearAvail(it) else avail(it) }?.let { place(a, it, 1) }
            for (m in mods) { avail(m)?.let { place(m, it, 1) }; for (g in gearOf(m, "gears")) gear(g) }
            for (g in gears) gear(g)
        }

        fun ware(w: Element) {
            val bio = w.text("improvementsource")?.trim() == "Bioware"
            val grade = pack?.let { p -> CyberwareEditor.grades(p, bio).firstOrNull { it.child("name")?.textContent?.trim() == w.text("grade")?.trim() } }
            val extra = grade?.child("avail")?.textContent?.trim()?.removePrefix("+")?.toIntOrNull() ?: 0
            val kids = w.child("children")?.children("cyberware").orEmpty().filter { it.text("includedinparent")?.trim() != "True" }
            avail(w, extra, kids) { avail(it, extra) }?.let { place(w, it, 1) }
            for (ch in w.child("children")?.children("cyberware").orEmpty()) ware(ch)
            for (g in gearOf(w, "gears")) gear(g)
        }
        for (w in c.root.child("cyberwares")?.children("cyberware").orEmpty()) ware(w)

        return Result(over, used, slots)
    }
}
