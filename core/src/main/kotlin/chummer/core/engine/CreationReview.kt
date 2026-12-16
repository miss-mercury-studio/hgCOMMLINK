package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.GameData
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text

/**
 * What stands between a Karma-build character in creation and finishing it, following the checks Chummer runs when you
 * choose to create the character (`ValidateCharacter` and `CheckCharacterValidity`). Only some of Chummer's checks are
 * ported; [notChecked] says which kinds are not, so a clean review is not a promise that Chummer will accept the file.
 *
 *  - [problems] stop a character from being finished: karma overspent, quality limits, knowledge points over the pool,
 *    magic switched on without a tradition.
 *  - [warnings] are things Chummer asks you to confirm, such as karma that will be lost because only a limited amount
 *    carries over into the career.
 */
data class CreationReview(val problems: List<String>, val warnings: List<String>, val notChecked: List<String>) {
    val canFinish get() = problems.isEmpty()

    companion object {
        fun of(c: CharacterFile, settings: CharacterSettings, data: GameData? = null): CreationReview {
            val ledger = KarmaLedger.of(c, settings, data)
            val problems = ArrayList(ledger.problems)

            // Magic needs a tradition (Chummer: "No Magic Tradition has been selected").
            val magic = c.root.text("magenabled")?.trim().equals("True", true)
            val tradition = c.root.child("tradition")?.text("name")?.trim().orEmpty()
            if (magic && c.root.text("magician")?.trim().equals("True", true) && tradition.isEmpty()) problems += "No magic tradition has been chosen"

            problems += metagenicProblems(c, settings)
            problems += attributesAtMaximumProblems(c, settings)

            // Nuyen: what the character carries against what the karma-to-nuyen budget gives, and the availability limit.
            val warnings = ArrayList<String>()
            if (c.root.text("adept")?.trim().equals("True", true) && data != null) {
                val pp = PowerPoints.of(c, settings, data)
                if (pp.used > pp.total + 0.001) problems += "Power points used %.2f of %.2f".format(java.util.Locale.ROOT, pp.used, pp.total)
            }
            if (data != null) {
                val nuyen = NuyenLedger.of(c, settings, data)
                if (nuyen.remaining < -0.004) problems += "Nuyen overspent by ¥" + "%,d".format(Math.round(-nuyen.remaining))
                if (nuyen.unreadable.isNotEmpty()) warnings += "Prices not counted yet: " + nuyen.unreadable.take(5).joinToString() + if (nuyen.unreadable.size > 5) ", ..." else ""
                problems += availabilityProblems(c, settings, data)
                problems += vehicleProblems(c, settings, data)
            }
            // Chummer asks to confirm when free points are left over; they are lost.
            PointsLedger.of(c, data, settings = settings)?.let { p ->
                // More free points spent than the priorities give stops finishing (Chummer's "over allotted ... point limit"). The app's own
                // editing falls back to karma when a pool is empty, so this shows up in files from elsewhere.
                listOf(
                    "Attribute" to p.attributes, "Special Attribute" to p.special, "Active Skill" to p.skills, "Skill Group" to p.groups,
                ).forEach { (label, pool) -> if (pool.left < 0) problems += "${-pool.left} over allotted $label point limit" }
                if (p.attributes.left > 0) warnings += "${p.attributes.left} attribute points unspent"
                if (p.special.left > 0) warnings += "${p.special.left} special attribute points unspent"
                if (p.skills.left > 0) warnings += "${p.skills.left} skill points unspent"
                if (p.groups.left > 0) warnings += "${p.groups.left} skill group points unspent"
            }
            val carryover = settings.karmaCost["karmacarryover"] ?: 7
            if (ledger.remaining > carryover) {
                warnings += "${ledger.remaining} karma left but only $carryover carry over into the career; the rest is lost"
            }
            if (ledger.notCounted.isNotEmpty()) warnings += "Not counted in the karma total yet: ${ledger.notCounted.joinToString()}"

            return CreationReview(
                problems, warnings,
                notChecked = listOf(
                    "skill limits per metatype and group", "contact limits", "prototype transhuman rules",
                    "cyberware capacity", "vehicle weapon mounts and illegal drone downgrades",
                ),
            )
        }
    }
}

/**
 * Items whose availability is over the settings' limit (12 by default), as Chummer's creation check reports them. Ware counts its
 * grade's availability modifier. Items with an availability the evaluator cannot read are skipped.
 */
internal fun availabilityProblems(c: CharacterFile, settings: CharacterSettings, data: GameData): List<String> {
    val limit = settings.int("availability", 12)
    val out = ArrayList<String>()
    val pack = data as? chummer.core.DataPack
    fun check(e: org.w3c.dom.Element, extra: Int = 0) {
        val rating = e.text("rating")?.trim()?.toIntOrNull() ?: 0
        val v = Availability.parse(e.text("avail").orEmpty(), rating, e.text("minrating")?.trim()?.toIntOrNull() ?: 0) ?: return
        if (v.number + extra > limit) out += "${e.text("name")?.trim()} has availability ${v.number + extra} (limit $limit)"
    }
    for (g in c.root.child("gears")?.children("gear").orEmpty()) check(g)
    for (w in c.root.child("weapons")?.children("weapon").orEmpty()) { check(w); for (a in w.child("accessories")?.children("accessory").orEmpty()) if (a.text("included")?.trim() != "True") check(a) }
    for (a in c.root.child("armors")?.children("armor").orEmpty()) { check(a); for (m in a.child("armormods")?.children("armormod").orEmpty()) if (m.text("included")?.trim() != "True") check(m) }
    fun ware(w: org.w3c.dom.Element) {
        val bio = w.text("improvementsource")?.trim() == "Bioware"
        val grade = pack?.let { p -> CyberwareEditor.grades(p, bio).firstOrNull { it.child("name")?.textContent?.trim() == w.text("grade")?.trim() } }
        check(w, grade?.child("avail")?.textContent?.trim()?.removePrefix("+")?.toIntOrNull() ?: 0)
        for (ch in w.child("children")?.children("cyberware").orEmpty()) ware(ch)
    }
    for (w in c.root.child("cyberwares")?.children("cyberware").orEmpty()) ware(w)
    return out
}


/**
 * Chummer's metagenic check: with a metagenic limit above 0 (a bonus of the metatype), the karma of the positive and of the negative
 * metagenic qualities the user chose may each be at most the limit, and the negative must equal the positive or be one less.
 * [positive] is the sum of the positive ones' karma and [negative] the sum of the negative ones' (written as a positive number).
 */
internal fun metagenicProblems(positive: Int, negative: Int, limit: Int): List<String> = buildList {
    if (limit <= 0) return@buildList
    if (negative > limit) add("Too many negative Metagenic qualities. Current: $negative Maximum: $limit")
    if (positive > limit) add("Too many positive Metagenic qualities. Current: $positive Maximum: $limit")
    if (negative != positive && negative != positive - 1) add("Negative Metagenic Qualities are unbalanced. Current: $negative Expected: ${positive - 1} or $positive")
}

private fun metagenicProblems(c: CharacterFile, settings: CharacterSettings): List<String> {
    val set = ImprovementSet(Improvement.parseAll(c.root), isCareer = false)
    val limit = standardRound(set.valueOf("MetageneticLimit"))
    if (limit <= 0) return emptyList()
    // Qualities that come with the metatype or heritage do not count (Chummer's `Quality.ContributeToMetagenicLimit`).
    val free = setOf("Metatype", "MetatypeRemovable", "MetatypeRemovedAtChargen", "Heritage")
    var positive = 0
    var negative = 0
    for (q in c.root.child("qualities")?.children("quality").orEmpty()) {
        if (q.text("metagenic")?.trim().equals("True", true) != true) continue
        if (q.text("qualitysource")?.trim() in free) continue
        val bp = q.text("bp")?.trim()?.toIntOrNull() ?: 0
        if (q.text("qualitytype")?.trim().equals("Negative", true)) negative += kotlin.math.abs(bp) else positive += bp
    }
    return metagenicProblems(positive, negative, limit)
}

/** How many standard attributes may be at their metatype maximum in creation (the settings' `maxnumbermaxattributescreate`, 1 by default; 2 where the old "allow second max attribute" is on). */
internal fun maxAttributesAtMaximum(settings: CharacterSettings): Int =
    settings.int("maxnumbermaxattributescreate", if (settings.bool("allow2ndmaxattribute")) 2 else 1)

/** Chummer's "N Attribute(s) is/are at their metatype maximum when only M is/are allowed" (standard attributes only). */
internal fun attributesAtMaximumProblems(c: CharacterFile, settings: CharacterSettings): List<String> {
    val allowed = maxAttributesAtMaximum(settings)
    val results = AttributeEngine.forFile(c, settings.toRuleSettings())
    val atMax = PointsLedger.STANDARD.count { name -> results[name]?.let { it.totalMaximum > 0 && it.value == it.totalMaximum } == true }
    return if (atMax > allowed) listOf("$atMax Attribute(s) is/are at their metatype maximum when only $allowed is/are allowed.") else emptyList()
}
