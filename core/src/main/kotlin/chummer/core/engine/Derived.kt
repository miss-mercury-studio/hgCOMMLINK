package chummer.core.engine

import chummer.core.data.CharacterSettings
import kotlin.math.ceil

/**
 * Stats derived from attributes and improvements: limits, initiative, condition monitors,
 * lift and carry, and the simple attribute-sum pools. Formulas follow Shadowrun 5e and were
 * checked against Chummer's own print output (see GoldenExportDerivedTest).
 *
 * Not yet covered: armor and the armor-based resistance pools,
 * movement, and limit modifiers that depend on a condition.
 */
class DerivedStats(
    private val improvements: ImprovementSet,
    private val attributes: Map<String, AttributeResult>,
    private val essence: Double,
    private val settings: CharacterSettings,
) {
    private fun attr(name: String) = attributes[name]?.totalValue ?: 0
    private fun improvement(type: String, name: String = ""): Int = standardRound(improvements.valueOf(type, name))

    private fun third(x: Double) = ceil(x / 3.0 - 1e-9).toInt()

    /** An A.I.'s Physical limit is its home node vehicle's Handling, so 0 without one (home nodes are not tracked here); `isAI` is set below. */
    val limitPhysical: Int get() = if (isAI) 0 else third(attr("STR") * 2.0 + attr("BOD") + attr("REA")) + improvement("PhysicalLimit")
    val limitMental: Int get() = third(attr("LOG") * 2.0 + attr("INT") + attr("WIL")) + improvement("MentalLimit")
    val limitSocial: Int get() = third(attr("CHA") * 2.0 + attr("WIL") + essence) + improvement("SocialLimit")
    val limitAstral: Int get() = maxOf(limitMental, limitSocial)

    /** Initiative score and number of initiative dice, kept within the settings' limits. */
    class Initiative(val value: Int, val dice: Int)

    val initiative: Initiative
        get() {
            val value = attr("REA") + attr("INT") + improvement("Initiative")
            val dice = 1 + improvement("InitiativeDice") + improvement("InitiativeDiceAdd")
            return Initiative(value, dice.coerceIn(settings.int("mininitiativedice", 1), settings.int("maxinitiativedice", 5)))
        }

    /** Astral initiative as Chummer prints it: twice Intuition plus the wound modifier, with the settings' astral initiative dice (3 by default). */
    fun astralInitiative(wound: Int): Initiative =
        Initiative(attr("INT") * 2 + wound, minOf(settings.int("minastralinitiativedice", 3), settings.int("maxastralinitiativedice", 3)))

    /** How a number is made up: its parts in order, then the total. Lines with a zero bonus are left out. */
    class Breakdown(val title: String, val lines: List<Line>, val total: Int) {
        class Line(val label: String, val value: String) {
            constructor(label: String, value: Int) : this(label, value.toString())
        }
    }

    private fun bonus(value: Int) = if (value != 0) listOf(Breakdown.Line("Bonuses (gear, ware, qualities, spells)", value)) else emptyList()

    /** The breakdown of a limit: the weighted attributes, the division by three (rounded up) and the improvements. */
    private fun limitBreakdown(title: String, parts: List<Triple<String, Int, Int>>, total: Int, bonus: Int): Breakdown {
        val sum = parts.sumOf { it.second * it.third }
        return Breakdown(
            title,
            parts.map { (label, value, weight) -> Breakdown.Line(label + if (weight != 1) " x$weight" else "", value * weight) } +
                Breakdown.Line("Sum divided by 3, rounded up", ceil(sum / 3.0 - 1e-9).toInt()) + bonus(bonus),
            total,
        )
    }

    fun physicalLimitBreakdown() = limitBreakdown("Physical limit", listOf(Triple("Strength", attr("STR"), 2), Triple("Body", attr("BOD"), 1), Triple("Reaction", attr("REA"), 1)), limitPhysical, improvement("PhysicalLimit"))
    fun mentalLimitBreakdown() = limitBreakdown("Mental limit", listOf(Triple("Logic", attr("LOG"), 2), Triple("Intuition", attr("INT"), 1), Triple("Willpower", attr("WIL"), 1)), limitMental, improvement("MentalLimit"))

    /** The social limit adds Essence, as a decimal, to the sum before dividing by three. */
    fun socialLimitBreakdown(): Breakdown {
        val sum = attr("CHA") * 2.0 + attr("WIL") + essence
        return Breakdown(
            "Social limit",
            listOf(
                Breakdown.Line("Charisma x2", attr("CHA") * 2), Breakdown.Line("Willpower", attr("WIL")),
                Breakdown.Line("Essence", "%.2f".format(essence)),
                Breakdown.Line("Sum divided by 3, rounded up", ceil(sum / 3.0 - 1e-9).toInt()),
            ) + bonus(improvement("SocialLimit")),
            limitSocial,
        )
    }

    /** Initiative: Reaction plus Intuition plus improvements, less any wound modifier ([wound], zero or negative). Dice are 1 plus extra dice. */
    fun initiativeBreakdown(wound: Int) = Breakdown(
        "Initiative",
        listOf(Breakdown.Line("Reaction", attr("REA")), Breakdown.Line("Intuition", attr("INT"))) + bonus(improvement("Initiative")) +
            (if (wound != 0) listOf(Breakdown.Line("Wound modifier", wound)) else emptyList()),
        initiative.value + wound,
    )

    fun physicalMonitorBreakdown(): Breakdown {
        val stat = if (isAI) "DEP" else "BOD"
        return Breakdown(
            "Physical condition monitor",
            listOf(Breakdown.Line("Base", 8), Breakdown.Line((if (isAI) "Depth" else "Body") + " ${attr(stat)} halved, rounded up", ceil(attr(stat) / 2.0).toInt())) + bonus(improvement("PhysicalCM")),
            physicalCM,
        )
    }

    fun stunMonitorBreakdown() = Breakdown(
        "Stun condition monitor",
        listOf(Breakdown.Line("Base", 8), Breakdown.Line("Willpower ${attr("WIL")} halved, rounded up", ceil(attr("WIL") / 2.0).toInt())) + bonus(improvement("StunCM")),
        stunCM,
    )

    /** Set for an A.I.: its physical track is the Core monitor (8 + half Depth, rounded up) and it has no stun track (Chummer gives it the home node's matrix monitor, which is not tracked here). */
    var isAI: Boolean = false

    val physicalCM: Int get() = 8 + ceil(attr(if (isAI) "DEP" else "BOD") / 2.0).toInt() + improvement("PhysicalCM")
    val stunCM: Int get() = if (isAI) 0 else 8 + ceil(attr("WIL") / 2.0).toInt() + improvement("StunCM")

    /** Boxes of overflow before death: Body plus one. */
    val cmOverflow: Int get() = attr("BOD") + 1 + improvement("CMOverflow")
    val physicalCMThresholdOffset: Int get() = improvement("CMThresholdOffset") + improvement("PhysicalCMThresholdOffset")
    val stunCMThresholdOffset: Int get() = improvement("CMThresholdOffset") + improvement("StunCMThresholdOffset")

    /** Boxes of damage per point of wound penalty: 3 plus improvements. */
    val cmThreshold: Int get() = maxOf(1, 3 + improvement("CMThreshold"))

    /**
     * The wound modifier (zero or negative) for [physicalFilled] and [stunFilled] boxes of damage, as `Character.RefreshWoundPenalties`:
     * every [cmThreshold] boxes beyond the threshold offset cost one die, unless an improvement ignores that track's penalty.
     */
    fun woundModifier(physicalFilled: Int, stunFilled: Int): Int {
        fun ignores(type: String) = improvements.all.any { it.enabled && it.type == type }
        val stun = if (ignores("IgnoreCMPenaltyStun")) 0 else minOf(0, stunCMThresholdOffset - minOf(stunFilled, stunCM)) / cmThreshold
        val physical = if (ignores("IgnoreCMPenaltyPhysical")) 0 else minOf(0, physicalCMThresholdOffset - minOf(physicalFilled, physicalCM)) / cmThreshold
        return stun + physical
    }

    /** Lift and carry limits come from expressions in the settings, for example `{STR} * 15`. */
    val liftWeight: Int get() = standardRound(settings.evaluate("liftlimitexpression", mapOf("STR" to attr("STR").toDouble()), "{STR} * 15"))
    val carryWeight: Int get() = standardRound(settings.evaluate("carrylimitexpression", mapOf("STR" to attr("STR").toDouble()), "{STR} * 10"))

    val composure: Int get() = attr("CHA") + attr("WIL") + improvement("Composure")
    val judgeIntentions: Int get() = attr("INT") + attr("CHA") + improvement("JudgeIntentions")
    val memory: Int get() = attr("LOG") + attr("WIL") + improvement("Memory")
    val surprise: Int get() = attr("REA") + attr("INT") + improvement("Surprise")
    val liftAndCarry: Int get() = attr("STR") + attr("BOD") + improvement("LiftAndCarry")
    val fatigueResist: Int get() = attr("BOD") + attr("WIL") + improvement("FatigueResist")
    val dodge: Int get() = attr("REA") + attr("INT") + improvement("Dodge")
    private fun addsEssence(type: String) = improvements.all.any { it.enabled && it.type == type }

    /**
     * Natural recovery pool for physical damage, as `Character.PhysicalCMNaturalRecovery`: twice Body plus improvements. An A.I. restores
     * Core damage with Software + Depth [Data Processing] instead: [software] is that skill's pool, or Depth - 1 when it has no such skill.
     * Essence is added when an improvement says so.
     */
    fun physicalRecovery(ai: Boolean = false, software: Int? = null): Int =
        (if (ai) (software ?: (attr("DEP") - 1)) else 2 * attr("BOD")) + improvement("PhysicalCMRecovery") +
            (if (addsEssence("AddESStoPhysicalCMRecovery")) essence.toInt() else 0)

    val physicalCMNaturalRecovery: Int get() = physicalRecovery()

    /** Natural recovery pool for stun damage: Body plus Willpower plus improvements, plus Essence when an improvement says so. */
    val stunCMNaturalRecovery: Int get() =
        attr("BOD") + attr("WIL") + improvement("StunCMRecovery") +
            (if (improvements.all.any { it.enabled && it.type == "AddESStoStunCMRecovery" }) essence.toInt() else 0)

    private fun sum(attrs: List<String>, vararg types: String) =
        attrs.sumOf { attr(it) } + standardRound(types.sumOf { improvements.valueOf(it) })

    /**
     * The dice a magician rolls to resist drain (a technomancer, fading): the tradition's attribute expression, such as
     * `{WIL} + {LOG}`, plus the drain (fading) resistance improvements (`Tradition.DrainValue`). Null when the
     * expression is empty or is not plain arithmetic over the character's attributes.
     */
    fun drainResistance(expression: String, fading: Boolean = false): Int? {
        if (expression.isBlank()) return null
        val vars = attributes.mapValues { it.value.totalValue.toDouble() }
        // Older files write the attributes without braces ("WIL + LOG"); Chummer adds them on load.
        val text = if ('{' in expression) expression else expression.replace(Regex("""\b(MAGAdept|BOD|AGI|REA|STR|CHA|INT|LOG|WIL|EDG|MAG|RES|ESS|DEP)\b"""), "{$1}")
        val base = chummer.core.Expr.evalOrNull(text, vars) ?: return null
        return standardRound(base + improvements.valueOf(if (fading) "FadingResistance" else "DrainResistance"))
    }

    /**
     * Resistance pools by their name in Chummer's print output. Each is the listed attributes plus the
     * improvements of the listed types. Spell defences also take the general "SpellResistance" improvement.
     * Immunity to toxins and pathogens is not handled yet.
     */
    fun resistances(): Map<String, Int> {
        val bw = listOf("BOD", "WIL")
        val m = linkedMapOf<String, Int>()
        m["judgeintentionsresist"] = sum(listOf("CHA", "WIL"), "JudgeIntentions", "JudgeIntentionsDefense")
        m["fatigueresist"] = sum(bw, "FatigueResist")
        m["radiationresist"] = sum(bw, "RadiationResist")
        m["sonicresist"] = sum(listOf("WIL"), "SonicResist")
        for (vector in listOf("Contact", "Ingestion", "Inhalation", "Injection")) {
            m["toxin${vector.lowercase()}resist"] = sum(bw, "Toxin${vector}Resist")
            m["pathogen${vector.lowercase()}resist"] = sum(bw, "Pathogen${vector}Resist")
        }
        m["physiologicaladdictionresistfirsttime"] = sum(bw, "PhysiologicalAddictionFirstTime")
        m["physiologicaladdictionresistalreadyaddicted"] = sum(bw, "PhysiologicalAddictionAlreadyAddicted")
        m["psychologicaladdictionresistfirsttime"] = sum(listOf("LOG", "WIL"), "PsychologicalAddictionFirstTime")
        m["psychologicaladdictionresistalreadyaddicted"] = sum(listOf("LOG", "WIL"), "PsychologicalAddictionAlreadyAddicted")
        m["indirectdefenseresist"] = dodge
        m["directmanaresist"] = sum(listOf("WIL"), "SpellResistance", "DirectManaSpellResist")
        m["directphysicalresist"] = sum(listOf("BOD"), "SpellResistance", "DirectPhysicalSpellResist")
        m["detectionspellresist"] = sum(listOf("LOG", "WIL"), "SpellResistance", "DetectionSpellResist")
        for (a in listOf("BOD", "AGI", "REA", "STR", "CHA", "INT", "LOG", "WIL")) {
            m["decrease${a.lowercase()}resist"] =
                sum(listOf(a, "WIL"), "SpellResistance", "Decrease${a}Resist")
        }
        m["illusionmanaresist"] = sum(listOf("LOG", "WIL"), "SpellResistance", "ManaIllusionResist")
        m["illusionphysicalresist"] = sum(listOf("LOG", "INT"), "SpellResistance", "PhysicalIllusionResist")
        m["manipulationmentalresist"] = sum(listOf("LOG", "WIL"), "SpellResistance", "MentalManipulationResist")
        m["manipulationphysicalresist"] = sum(listOf("BOD", "STR"), "SpellResistance", "PhysicalManipulationResist")
        return m
    }
}
