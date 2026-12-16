package chummer.core.engine

import chummer.core.Expr
import chummer.core.child
import chummer.core.children
import chummer.core.text
import org.w3c.dom.Element
import kotlin.math.ceil

/**
 * One clip slot of a weapon: its number (1-based), whose it is ("" for the weapon's own, else the name of the Spare Clip style accessory that added it),
 * the ammunition in it (gear name and GUID, empty when the clip is empty), the rounds and the clip's capacity, and whether the weapon fires from it now.
 */
data class ClipInfo(val slot: Int, val owner: String, val ammo: String, val ammoGuid: String, val rounds: Int, val capacity: Int, val active: Boolean)

/**
 * One accessory fitted to a weapon: its GUID, name, the mount it sits on, its rating (0 when it has none), whether it comes with the weapon ([included],
 * so it cannot be sold or removed), whether it is on ([equipped]; one that is off adds nothing), and how many clip slots it adds.
 */
data class AccessoryInfo(
    val guid: String, val name: String, val mount: String, val rating: Int, val included: Boolean, val equipped: Boolean, val clipSlots: Int,
    /** Whether switching it on or off changes anything: it adds damage, AP, accuracy, recoil compensation, concealment or ammunition capacity. A Spare Clip, a sling or a strap does not, so it has no switch. */
    val switchable: Boolean = true,
)

/** A weapon's figures with accessories, loaded ammunition and the character's improvements applied. */
data class WeaponTotals(
    val name: String,
    val type: String,
    val category: String,
    val damage: String,
    val ap: String,
    val mode: String,
    val rc: String,
    val ammo: String,
    val reach: String,
    val accuracy: String,
    val conceal: String,
    val accessories: List<String>,
    val guid: String = "",
    /** Accessories can be added, and ammunition loaded (guns that need it; not melee, unarmed or gear-linked weapons). */
    val allowAccessory: Boolean = false,
    val canLoad: Boolean = false,
    /** A weapon the user bought, as opposed to one that comes with the character (Unarmed Attack) or another item. */
    val removable: Boolean = false,
    /** Clips that hold rounds now (they can be unloaded). */
    val loadedClips: Int = 0,
    /** The ammunition in the active clip, by its gear name ("Ammo: APDS"), and how many rounds are in it; empty when nothing is loaded. */
    val loadedAmmo: String = "",
    val loadedRounds: Int = 0,
    /** Every clip slot (only for a weapon that is loaded with ammunition): the weapon's own, then those Spare Clip style accessories added. */
    val clips: List<ClipInfo> = emptyList(),
    /** Every accessory fitted to the weapon, switched off ones included (the plain [accessories] names list only those that are on). */
    val fitted: List<AccessoryInfo> = emptyList(),
    /**
     * The dice pool for attacking with the weapon: the pool of the skill it uses, plus the character's bonus dice for its category or for this
     * weapon, plus the specialization bonus when a specialization of the skill fits it. Null when it is not worked out (no skill the character has,
     * a weapon built into a cyberlimb); see [WeaponEngine] for what is left out.
     */
    val pool: Int? = null,
    /** The skill the pool comes from, as the character has it ("Automatics", "Exotic Ranged Weapon (Laser Weapons)"); empty when [pool] is null. */
    val poolSkill: String = "",
)

/** What the weapon dice pool needs to know about one active skill: its calculated pool, its specializations, and whether specialization effects are switched off. */
data class WeaponSkill(val pool: Int, val specializations: List<String> = emptyList(), val specializationsDisabled: Boolean = false, val exotic: Boolean = false)

/**
 * Weapon figures, a port of the parts of Chummer's `Weapon` that decide damage, AP, accuracy, recoil
 * compensation and concealment. Accessory bonuses are read from the weapon as saved; the loaded ammunition is
 * the gear in the weapon's active ammo slot.
 *
 * The dice pool ([WeaponTotals.pool]) follows Chummer's manual-operation case: the skill's pool, plus bonus dice
 * for the weapon's category and for this weapon (`WeaponCategoryDice`, `WeaponSpecificDice` and the other
 * weapon-specific improvements), plus the specialization bonus (+2) when a specialization names the weapon, its
 * category or its `spec` / `spec2`, plus the dice of fitted accessories.
 *
 * Not yet covered: the wireless bonus and smartlink dice of the dice pool, ammunition pool bonuses (flechette
 * included), pools of weapons in cyberlimbs or on vehicles, expertise (+3 instead of +2), fire modes changed by
 * accessories, underbarrel weapons inheriting the parent's smartgun, and weapons with non-numeric damage
 * ("Special", "Chemical"), which are shown as stored.
 */
class WeaponEngine(
    private val root: Element,
    private val improvements: ImprovementSet,
    private val strength: Int,
    private val physicalLimit: Int,
    /** Weapon guid to the ammo slot to use instead of the saved one (for replaying a different state). */
    private val ammoSlots: Map<String, Int> = emptyMap(),
    /** The character's active skills by name, for the dice pool; with none given no pool is worked out. */
    private val skills: Map<String, WeaponSkill> = emptyMap(),
    /** What a matching specialization adds to the pool (Chummer's constant is 2). */
    private val specializationBonus: Int = 2,
) {
    private val gearByGuid: Map<String, Element> by lazy {
        val map = HashMap<String, Element>()
        fun walk(e: Element) {
            for (g in e.children("gear")) {
                g.text("guid")?.trim()?.let { map[it] = g }
                g.child("children")?.let(::walk)
            }
        }
        root.child("gears")?.let(::walk)
        map
    }

    private fun Element.t(tag: String) = text(tag).orEmpty().trim()

    /** An accessory's own rating, used by expressions in its bonuses. */
    private fun Element.rating() = t("rating").toIntOrNull() ?: 0

    private fun num(text: String, rating: Int = 0): Double? {
        val s = text.trim().removePrefix("+")
        if (s.isEmpty()) return 0.0
        return runCatching { Expr.eval(s.replace("{Rating}", rating.toString()).replace("Rating", rating.toString())) }.getOrNull()
    }

    fun all(): List<WeaponTotals> = root.child("weapons")?.children("weapon").orEmpty().map(::totals)

    private class Bonus(val damage: Double = 0.0, val ap: Double = 0.0, val accuracy: Double = 0.0)

    /** The gear in the weapon's active ammo slot, if any. */
    private fun loadedAmmo(w: Element): Element? {
        val slot = ammoSlots[w.t("guid")] ?: w.t("activeammoslot").toIntOrNull() ?: return null
        val clip = w.child("clips")?.children("clip")?.getOrNull(slot - 1) ?: return null
        return gearByGuid[clip.t("id")]
    }

    /** The clip holding the rounds in the weapon's active slot. */
    private fun activeClip(w: Element): Element? {
        val slot = ammoSlots[w.t("guid")] ?: w.t("activeammoslot").toIntOrNull() ?: return null
        return w.child("clips")?.children("clip")?.getOrNull(slot - 1)
    }

    /**
     * The bonus the loaded ammunition gives this weapon, as Chummer picks it: a flechette weapon (its damage says `(f)`, and it is not a
     * thrown or placed item, category Gear) uses the ammo's own flechette bonus when it has one; every other weapon uses its normal bonus.
     * So Flechette Rounds add their damage and AP to a rifle, but give nothing more to a slivergun that already fires flechettes.
     */
    private fun ammoBonus(w: Element): Element? {
        val gear = loadedAmmo(w) ?: return null
        val flechetteWeapon = w.t("damage").contains("(f)") && w.t("ammocategory").ifEmpty { w.t("category") } != "Gear"
        return (if (flechetteWeapon) gear.child("flechetteweaponbonus") else null) ?: gear.child("weaponbonus")
    }

    private fun totals(w: Element): WeaponTotals {
        val name = w.t("name")
        val category = w.t("category")
        val rating = w.t("rating").toIntOrNull() ?: 0
        val accessories = w.child("accessories")?.children("accessory").orEmpty().filter { it.t("equipped").equals("True", true) }
        val ammo = ammoBonus(w)

        // ---- damage ----
        var damageText = ammo?.t("damagereplace")?.takeIf { it.isNotEmpty() } ?: w.t("damage")
        damageText = damageText.replace("{Rating}", rating.toString())
        val damage = damage(w, name, category, damageText, accessories, ammo)

        // ---- armor penetration ----
        val ap = armorPenetration(w.t("ap"), accessories, ammo)

        // ---- accuracy ----
        val accuracy = accuracy(w.t("accuracy"), accessories, ammo, rating)

        // ---- recoil compensation ----
        val rc = recoil(w.t("rc"), accessories, rating)

        // ---- concealment ----
        val conceal = (num(w.t("conceal"), rating) ?: 0.0) + accessories.sumOf { num(it.t("conceal"), it.rating()) ?: 0.0 }

        val poolSkill = skillKey(w, category)
        val pool = dicePool(w, poolSkill, category, accessories)
        val capacityText = ammoCapacity(w.t("ammo"), accessories)
        val canLoad = w.t("requireammo").equals("True", true) && w.t("type").equals("Ranged", true) && w.t("weapontype") != "gear" && w.t("ammo").let { it.isNotEmpty() && it != "0" }
        return WeaponTotals(
            name, w.t("type"), category, damage, ap, w.t("mode").takeIf { it != "0" }.orEmpty(), rc,
            capacityText,
            w.t("reach"), accuracy, signed(conceal), accessories.map { it.t("name") }, w.t("guid"),
            allowAccessory = w.t("allowaccessory").equals("True", true) && w.t("weapontype") != "gear" && w.t("included") != "True",
            canLoad = canLoad,
            removable = w.t("included") != "True" && w.t("weapontype") != "gear" && !category.equals("Unarmed", true) && !w.t("name").equals("Unarmed Attack", true),
            loadedClips = w.child("clips")?.children("clip").orEmpty().count { (it.t("count").toIntOrNull() ?: 0) > 0 },
            loadedAmmo = loadedAmmo(w)?.t("name").orEmpty(), loadedRounds = activeClip(w)?.t("count")?.toIntOrNull() ?: 0,
            clips = if (canLoad) clipInfos(w, Regex("^([0-9]+)").find(capacityText.trim())?.groupValues?.get(1)?.toIntOrNull() ?: 0) else emptyList(),
            pool = pool, poolSkill = if (pool != null) poolSkill else "",
            fitted = w.child("accessories")?.children("accessory").orEmpty().map {
                val on = it.t("equipped").equals("True", true)
                val slots = it.t("ammoslots").toIntOrNull() ?: 0
                // The figures this engine reads from an accessory: if it has none of them, being off changes nothing. One already off keeps its switch, so it can be turned back on.
                val effect = listOf("damage", "damagetype", "ap", "accuracy", "rc", "conceal", "ammobonus").any { tag -> it.t(tag).let { v -> v.isNotBlank() && v != "0" && v != "+0" && v != "-0" } }
                AccessoryInfo(
                    it.t("guid"), it.t("name"), it.t("mount").takeIf { m -> m.isNotBlank() && m != "None" }.orEmpty(), it.rating(), it.t("included").equals("True", true),
                    on, slots, switchable = slots == 0 && (effect || !on),
                )
            },
        )
    }

    /** The active skill a weapon is used with (Chummer's `Weapon.GetSkill`): the weapon's own `useskill` (exotic ones with their kind), else by category. */
    private fun skillKey(w: Element, category: String): String {
        val useSkill = w.t("useskill")
        val kind = w.t("useskillspec")
        if (useSkill.isNotEmpty()) return if (useSkill.startsWith("Exotic ") && kind.isNotEmpty()) "$useSkill ($kind)" else useSkill
        val cat = if (category == "Special Weapons" && w.t("range").isNotEmpty()) w.t("range") else category
        return when (cat) {
            "Bows", "Crossbows" -> "Archery"
            "Assault Rifles", "Carbines", "Machine Pistols", "Submachine Guns" -> "Automatics"
            "Blades" -> "Blades"
            "Clubs", "Improvised Weapons" -> "Clubs"
            "Exotic Melee Weapons" -> "Exotic Melee Weapon ($kind)"
            "Exotic Ranged Weapons", "Special Weapons" -> "Exotic Ranged Weapon ($kind)"
            "Flamethrowers" -> "Exotic Ranged Weapon (Flamethrowers)"
            "Laser Weapons" -> "Exotic Ranged Weapon (Laser Weapons)"
            "Assault Cannons", "Grenade Launchers", "Missile Launchers", "Light Machine Guns", "Medium Machine Guns", "Heavy Machine Guns" -> "Heavy Weapons"
            "Shotguns", "Sniper Rifles", "Sporting Rifles" -> "Longarms"
            "Throwing Weapons" -> "Throwing Weapons"
            "Unarmed" -> "Unarmed Combat"
            else -> "Pistols"
        }
    }

    /** The attack dice pool, or null when the character lacks the skill (or the weapon sits in a cyberlimb, whose attribute is not worked out here). */
    private fun dicePool(w: Element, skillName: String, category: String, accessories: List<Element>): Int? {
        if (w.t("cyberware").equals("True", true)) return null
        val skill = skills[skillName] ?: return null
        val guid = w.t("guid")
        var modifier = improvements.valueOf("WeaponCategoryDice", category)
        if (guid.isNotEmpty()) for (type in listOf("WeaponSpecificDice", "WeaponSpecificDV", "WeaponSpecificAP", "WeaponSpecificAccuracy", "WeaponSpecificRange")) modifier += improvements.valueOf(type, guid)
        modifier += accessories.sumOf { num(it.t("dicepool"), it.rating()) ?: 0.0 }
        var pool = skill.pool + standardRound(modifier)
        if (skill.specializations.isNotEmpty() && !skill.exotic && !skill.specializationsDisabled) {
            val spec = listOf(w.t("name"), category, w.t("spec"), w.t("spec2")).filter { it.isNotEmpty() }.firstOrNull { it in skill.specializations }
            if (spec != null) pool += specializationBonus
        }
        return pool
    }

    /** Every clip slot: the weapon's own first, then each slot a Spare Clip style accessory adds. A weapon file lists only the clips that hold something. */
    private fun clipInfos(w: Element, capacity: Int): List<ClipInfo> {
        val owners = ArrayList<String>()
        repeat(maxOf(w.t("ammoslots").toIntOrNull() ?: 1, 1)) { owners += "" }
        for (a in w.child("accessories")?.children("accessory").orEmpty()) repeat(a.t("ammoslots").toIntOrNull() ?: 0) { owners += a.t("name") }
        val active = ammoSlots[w.t("guid")] ?: w.t("activeammoslot").toIntOrNull() ?: 1
        val clips = w.child("clips")?.children("clip").orEmpty()
        return owners.mapIndexed { i, owner ->
            val clip = clips.getOrNull(i)
            val gear = clip?.t("id")?.takeIf { it.isNotEmpty() }?.let { gearByGuid[it] }
            ClipInfo(i + 1, owner, gear?.t("name").orEmpty(), gear?.t("guid").orEmpty(), clip?.t("count")?.toIntOrNull() ?: 0, capacity, i + 1 == active)
        }
    }

    /** Ammo capacity such as `38(c)`, raised by extended-clip style accessories (a percentage of the base). */
    private fun ammoCapacity(stored: String, accessories: List<Element>): String {
        val m = Regex("^([0-9]+)(.*)$").find(stored.trim()) ?: return stored
        val percent = accessories.sumOf { num(it.t("ammobonus"), it.rating()) ?: 0.0 }
        if (percent == 0.0) return stored
        return "${standardRound(m.groupValues[1].toInt() * (1 + percent / 100))}${m.groupValues[2]}"
    }

    private fun signed(v: Double): String {
        val n = standardRound(v)
        return if (n > 0) "+$n" else n.toString()
    }

    private fun damage(w: Element, name: String, category: String, stored: String, accessories: List<Element>, ammo: Element?): String {
        var text = stored.replace("{STR}", strength.toString())
        var type = ""
        var extra = ""
        if (text.contains("P or S")) { type = "P or S"; text = text.replace("P or S", "") }
        else if (text.contains('P')) { type = "P"; text = text.replace("P", "") }
        else if (text.contains('S')) { type = "S"; text = text.replace("S", "") }
        else if (text.contains("(M)")) { type = "M"; text = text.replace("(M)", "") }
        for (e in listOf("(e)", "(f)", "(fire)")) if (text.contains(e)) { extra = e; text = text.replace(e, ""); break }
        var splash = ""
        if (text.contains("/m)") || text.contains(" Radius)")) {
            val start = text.indexOf('(')
            val end = text.indexOf(')')
            if (start in 0 until end) { splash = " " + text.substring(start, end + 1); text = text.removeRange(start, end + 1).trim() }
        }
        val base = Expr.evalOrNull(text) ?: return stored

        var bonus = improvements.valueOf("WeaponCategoryDV", category) + improvements.valueOf("WeaponCategoryDV", name)
        if (name == "Unarmed Attack") {
            if (type == "S" && improvements.matching("UnarmedDVPhysical").isNotEmpty()) type = "P"
            bonus += improvements.valueOf("UnarmedDV")
        }
        for (a in accessories) {
            a.t("damagetype").takeIf { it.isNotEmpty() }?.let { type = ""; extra = it }
            bonus += num(a.t("damage"), a.rating()) ?: 0.0
        }
        if (ammo != null) {
            ammo.t("damagetype").takeIf { it.isNotEmpty() }?.let { type = ""; extra = it }
            bonus += num(ammo.t("damage")) ?: 0.0
        }
        return "${standardRound(base + bonus)}$type$extra$splash"
    }

    private fun armorPenetration(stored: String, accessories: List<Element>, ammo: Element?): String {
        var base = ammo?.t("apreplace")?.takeIf { it.isNotEmpty() } ?: stored
        base = base.trim()
        val value = if (base == "-" || base.isEmpty()) 0.0 else base.toDoubleOrNull() ?: return stored
        val bonus = accessories.sumOf { num(it.t("ap"), it.rating()) ?: 0.0 } + (ammo?.let { num(it.t("ap")) } ?: 0.0)
        val total = standardRound(value + bonus)
        return if (total == 0) "-" else total.toString()
    }

    private fun accuracy(stored: String, accessories: List<Element>, ammo: Element?, rating: Int): String {
        val baseText = (ammo?.t("accuracyreplace")?.takeIf { it.isNotEmpty() } ?: stored).trim()
        val base = if (baseText.equals("Physical", true)) physicalLimit.toDouble() else baseText.toDoubleOrNull() ?: return stored
        var bonus = 0.0
        // Smartgun and sight accessories do not stack with each other: only the best counts.
        val nonStacking = ArrayList<Double>()
        for (a in accessories) {
            val v = num(a.t("accuracy"), a.rating()) ?: continue
            if (v == 0.0) continue
            if (a.t("name").startsWith("Smartgun") || a.t("name").contains("Sight")) nonStacking += v else bonus += v
        }
        nonStacking.maxOrNull()?.let { bonus += it }
        ammo?.let { bonus += num(it.t("accuracy")) ?: 0.0 }
        val total = standardRound(base + bonus)
        val shownBase = standardRound(base)
        return if (!baseText.equals("Physical", true) && shownBase != total) "$shownBase ($total)" else total.toString()
    }

    private fun recoil(stored: String, accessories: List<Element>, rating: Int): String {
        val free = 1 + ceil(strength / 3.0).toInt()
        val base = num(stored.substringBefore('(').ifBlank { "0" }, rating)?.let { standardRound(it) } ?: 0
        // Accessories in the same recoil group do not stack: the best one counts; group 0 always stacks.
        fun sum(deployable: Boolean): Int {
            val chosen = accessories.filter { it.t("rcdeployable").equals("True", true) == deployable }
            var total = 0.0
            for ((group, list) in chosen.groupBy { it.t("rcgroup").ifEmpty { "0" } }) {
                val values = list.map { num(it.t("rc"), it.rating()) ?: 0.0 }
                total += if (group == "0") values.sum() else values.maxOrNull() ?: 0.0
            }
            return standardRound(total)
        }
        val plain = free + base + sum(false)
        val deploy = sum(true)
        return if (deploy != 0) "$plain (${plain + deploy})" else plain.toString()
    }
}
