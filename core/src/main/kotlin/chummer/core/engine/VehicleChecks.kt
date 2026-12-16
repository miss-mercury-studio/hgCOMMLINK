package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.GameData
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.w3c.dom.Element

/**
 * The vehicle and drone rules of Chummer's creation check (`CheckCharacterValidity`), in the part that can be read from a saved file:
 *  - availability: a vehicle, a mod that did not come with it, or gear in it over the settings' limit;
 *  - mod slots: more slots used by added mods than the vehicle has. Which rule applies follows Chummer: with the Rigger 5 book on, a
 *    drone under the drone-mods rule has its own slot count (downgrades give slots back, once), any other vehicle has slots per mod
 *    category; without the book the vehicle has Body (at least 4) plus `addslots`.
 *
 * Not ported: slots taken by weapon mounts, mods that change Body by a formula, capacity of the gear and ware inside a vehicle, the
 * "illegal downgrade" check (a downgrade taking a figure below its minimum), and the restricted gear allowance.
 */
internal fun vehicleProblems(c: CharacterFile, settings: CharacterSettings, data: GameData): List<String> {
    val out = ArrayList<String>()
    val limit = settings.int("availability", 12)
    val vehicles = c.root.child("vehicles")?.children("vehicle").orEmpty()
    fun over(e: Element, owner: String? = null) {
        val rating = e.text("rating")?.trim()?.toIntOrNull() ?: 0
        val v = Availability.parse(e.text("avail").orEmpty(), rating, e.text("minrating")?.trim()?.toIntOrNull() ?: 0) ?: return
        if (v.number > limit) out += "${e.text("name")?.trim()}${owner?.let { " ($it)" }.orEmpty()} has availability ${v.number} (limit $limit)"
    }
    for (v in vehicles) {
        val name = v.text("name")?.trim().orEmpty()
        over(v)
        for (m in v.child("mods")?.children("mod").orEmpty()) if (!isTrue(m, "included")) over(m, name)
        for (g in v.child("gears")?.children("gear").orEmpty()) if (!isTrue(g, "included")) over(g, name)
    }
    val rigger5 = "R5" in settings.books
    val droneRule = settings.bool("dronemods")
    val overSlots = ArrayList<String>()
    for (v in vehicles) {
        val name = v.text("name")?.trim().orEmpty()
        val mods = v.child("mods")?.children("mod").orEmpty().filter { !isTrue(it, "included") && it.text("equipped")?.trim()?.equals("False", true) != true }
        val drone = v.text("category")?.trim().orEmpty().startsWith("Drones")
        val slots = HashMap<Element, Int>()
        var readable = true
        for (m in mods) {
            val s = VehicleFormula.slots(m.text("slots").orEmpty().ifBlank { "0" }, m.text("rating")?.trim()?.toIntOrNull() ?: 0, v)
            if (s == null) readable = false else slots[m] = s
        }
        if (!readable) continue
        fun downgrade(m: Element) = m.child("downgrade") != null || (m.text("sourceid")?.trim()?.let { data[it]?.element }?.child("downgrade") != null)
        fun category(m: Element) = m.text("category")?.trim().orEmpty()
        val body = VehicleFormula.figure(v, "body").toInt()
        fun add(tag: String) = v.text(tag)?.trim()?.toIntOrNull() ?: 0
        val over = when {
            rigger5 && drone && droneRule -> {
                var first = true
                var gained = 0
                for (m in mods) {
                    val s = slots.getValue(m)
                    if (s >= 0) continue
                    if (downgrade(m)) { if (first) { gained += -s; first = false } } else gained += -s
                }
                val used = mods.filter { !downgrade(it) }.sumOf { slots.getValue(it) }
                used > (v.text("modslots")?.trim()?.toIntOrNull() ?: body) + gained
            }
            rigger5 -> listOf("Powertrain", "Protection", "Weapons", "Body", "Electromagnetic", "Cosmetic").any { cat ->
                val total = body + add(cat.lowercase().let { if (it == "weapons") "weaponmodslots" else it + "modslots" })
                mods.filter { category(it).equals(cat, true) }.sumOf { slots.getValue(it) } > total
            }
            else -> {
                // Total Body counts the mods' own Body bonus; a bonus that is not a plain number cannot be read here, so that vehicle is left out.
                var totalBody = body
                for (m in mods) {
                    val bonus = m.text("sourceid")?.trim()?.let { data[it]?.element }?.child("bonus")?.child("body")?.textContent?.trim() ?: continue
                    totalBody += bonus.toIntOrNull() ?: run { readable = false; 0 }
                }
                readable && mods.sumOf { slots.getValue(it) } > maxOf(totalBody, 4) + add("addslots")
            }
        }
        if (over) overSlots += name
    }
    if (overSlots.isNotEmpty()) out += "More vehicle mod slots used than the vehicle has: " + overSlots.joinToString()
    return out
}

private fun isTrue(e: Element, tag: String) = e.text(tag)?.trim().equals("True", true)
