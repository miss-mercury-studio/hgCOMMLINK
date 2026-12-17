package chummer.core.engine

import chummer.core.Expr
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.w3c.dom.Element

/**
 * Matrix initiative, as Chummer prints it: Intuition plus the Data Processing of the active commlink (or, for an A.I.,
 * of its home node) plus the wound modifier, with the cold sim or hot sim dice of the settings.
 *
 * Not covered: a commlink or home node that is a vehicle (an A.I. in a vehicle takes the better of Pilot and Data Processing),
 * the augmented reality figure (which is the ordinary initiative).
 */
object Matrix {
    /** Matrix initiative for one kind of simulation. */
    class Line(val value: Int, val dice: Int)

    class Result(val cold: Line, val hot: Line, val commlink: String) {
        /** True for an A.I., which always has the hot sim figure. */
        val sameBoth get() = cold.value == hot.value && cold.dice == hot.dice
    }

    private fun Element.flag(tag: String) = text(tag)?.trim().let { it == "1" || it.equals("True", true) }

    private fun all(root: Element): List<Element> {
        val out = ArrayList<Element>()
        val nodes = root.getElementsByTagName("*")
        for (i in 0 until nodes.length) (nodes.item(i) as? Element)?.let(out::add)
        return out
    }

    private fun inVehicle(e: Element): Boolean {
        var p = e.parentNode
        while (p != null) { if ((p as? Element)?.tagName == "vehicles") return true; p = p.parentNode }
        return false
    }

    /** A commlink or deck: gear that can form a persona on its own, or that has a part which forms one with it as the parent. */
    fun isCommlink(e: Element): Boolean =
        e.text("canformpersona").orEmpty().contains("Self") ||
            e.child("children")?.children("gear").orEmpty().any { it.text("canformpersona").orEmpty().contains("Parent") }

    private fun items(root: Element, flagName: String): List<Element> =
        all(root).filter { it.child("canformpersona") != null && it.flag(flagName) && isCommlink(it) }

    /** The expression of a Matrix attribute, with `Rating`, `{ATT}` and `FixedValues(...)` worked out. */
    private fun evaluate(expression: String, rating: Int, attrs: Map<String, Double>): Int {
        var text = expression.trim().trimStart('+')
        Regex("""FixedValues\((.*?)\)""").replace(text) { m ->
            val values = m.groupValues[1].split(',').map { it.trim() }
            values.getOrNull((rating - 1).coerceIn(0, maxOf(0, values.size - 1))).orEmpty()
        }.also { text = it }
        text = text.replace("{Rating}", rating.toString()).replace("Rating", rating.toString())
        return standardRound(Expr.evalOrNull(text, attrs) ?: 0.0)
    }

    /** One Matrix attribute of a node and what its equipped plug-ins add (Chummer's `GetTotalMatrixAttribute`). */
    private fun total(e: Element, attribute: String, extra: String, attrs: Map<String, Double>): Int {
        val rating = e.text("rating")?.trim()?.toIntOrNull() ?: 0
        val commlink = isCommlink(e)
        val device = e.text("devicerating").orEmpty().trim()
        var expr = e.text(attribute).orEmpty().trim()
        if (expr.isEmpty()) expr = if (device.isEmpty()) (if (commlink) "2" else "0") else device
        if (e.text("name")?.trim() == "Living Persona") expr += extra
        return evaluate(expr, rating, attrs) + bonus(e, attrs)
    }

    /** What the equipped plug-ins of [e] add to Data Processing. */
    private fun bonus(e: Element, attrs: Map<String, Double>): Int {
        var sum = if (e.text("overclocked")?.trim() == "Data Processing") 1 else 0
        for (child in e.child("children")?.children("gear").orEmpty()) sum += plugin(child, attrs)
        return sum
    }

    private fun plugin(e: Element, attrs: Map<String, Double>): Int {
        if (e.text("equipped")?.trim()?.let { it.equals("False", true) || it == "0" } == true) return 0
        val rating = e.text("rating")?.trim()?.toIntOrNull() ?: 0
        val own = e.text("moddataprocessing").orEmpty().trim().let { if (it.isEmpty()) 0 else evaluate(it, rating, attrs) }
        return own + e.child("children")?.children("gear").orEmpty().sumOf { plugin(it, attrs) }
    }

    fun of(
        root: Element, set: ImprovementSet, attributes: Map<String, AttributeResult>, settings: CharacterSettings,
        isAI: Boolean, wound: Int,
    ): Result? {
        val attrs = attributes.mapValues { it.value.totalValue.toDouble() }
        val intuition = attributes["INT"]?.totalValue ?: 0
        // The last one marked active wins, as when Chummer loads the file.
        val node = (if (isAI) items(root, "homenode").lastOrNull { !inVehicle(it) } else items(root, "active").lastOrNull()) ?: return null
        val persona = set.matching("LivingPersonaDataProcessing").joinToString("") { it.improvedName }
        val dp = total(node, "dataprocessing", persona, attrs)
        val diceBonus = standardRound(set.valueOf("MatrixInitiativeDice"))
        val name = node.text("name").orEmpty().trim()
        if (isAI) {
            val dice = minOf(
                settings.int("minhotsiminitiativedice", 4) + diceBonus + standardRound(set.valueOf("MatrixInitiativeDiceAdd")),
                settings.int("maxinitiativedice", 5),
            )
            val line = Line(intuition + wound + dp, dice)
            return Result(line, line, name)
        }
        val value = intuition + dp + wound + standardRound(set.valueOf("MatrixInitiative"))
        return Result(
            Line(value, minOf(settings.int("mincoldsiminitiativedice", 3) + diceBonus, settings.int("maxcoldsiminitiativedice", 5))),
            Line(value, minOf(settings.int("minhotsiminitiativedice", 4) + diceBonus, settings.int("maxhotsiminitiativedice", 5))),
            name,
        )
    }
}
