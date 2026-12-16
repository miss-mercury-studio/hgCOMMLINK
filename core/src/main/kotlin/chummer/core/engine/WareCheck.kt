package chummer.core.engine

import chummer.core.child
import chummer.core.children
import chummer.core.text
import org.w3c.dom.Element

/**
 * Chummer's creation checks for cyberware and bioware (`CheckCharacterValidity`): an item may not use more capacity than it has
 * ("The following N items are over their Capacity", only where the settings enforce capacity), and its grade may not be one the
 * settings ban ("Cyber/Bioware Grade limit exceeded"). A grade that needs a quality (Adapsin, Burnout's Way) is not checked, and
 * neither is the ware fitted to vehicles.
 */
internal object WareCheck {
    const val GRADE_MESSAGE = "Cyber/Bioware Grade limit exceeded for the following items:"

    fun problems(cyberwares: Element?, enforceCapacity: Boolean, bannedGrades: List<String>): List<String> {
        val all = cyberwares?.children("cyberware").orEmpty().flatMap { descendants(it) }
        val out = ArrayList<String>()
        if (enforceCapacity) {
            val over = all.filter { remaining(it)?.let { r -> r < -1e-9 } == true }.map { displayName(it) }
            if (over.isNotEmpty()) out += "The following ${over.size} items are over their Capacity:" + over.joinToString("") { "\n- $it" }
        }
        if (bannedGrades.isNotEmpty()) {
            // Chummer matches the whole name or any banned name inside it ("Used" bans "Used (Adapsin)").
            val banned = all.filter { w ->
                val grade = w.text("grade")?.trim().orEmpty()
                grade.isNotEmpty() && w.text("parentid")?.trim().isNullOrEmpty() && bannedGrades.any { grade == it || grade.contains(it) }
            }.map { displayName(it) }
            if (banned.isNotEmpty()) out += GRADE_MESSAGE + banned.joinToString("") { "\n\t$it" }
        }
        return out
    }

    private fun descendants(w: Element): List<Element> = listOf(w) + w.child("children")?.children("cyberware").orEmpty().flatMap { descendants(it) }

    private fun displayName(w: Element): String {
        val extra = w.text("extra")?.trim().orEmpty()
        return w.text("name")?.trim().orEmpty() + if (extra.isNotEmpty()) " ($extra)" else ""
    }

    private fun number(text: String, rating: Int, minRating: Int): Double? {
        val t = text.trim().replace("{MinRating}", "MinRating")
        if (t.isEmpty()) return 0.0
        return CyberwareEditor.formula(t, rating, minRating)
    }

    /** What an item takes of what holds it: the bracketed part (`4/[2]` takes 2, `[3]` takes 3, `[*]` nothing); a plain number takes itself. */
    private fun used(capacity: String, rating: Int, minRating: Int): Double {
        val t = capacity.trim()
        val slash = t.indexOf("/[")
        val part = when {
            slash >= 0 -> t.substring(slash + 2, maxOf(t.lastIndexOf(']'), slash + 2))
            t.startsWith("[") -> t.removePrefix("[").removeSuffix("]")
            else -> t
        }
        if (part == "*") return 0.0
        return number(part, rating, minRating) ?: 0.0
    }

    /**
     * What is left of an item's own capacity, or null when it has none to count (a bracket-only capacity such as `[2]`, which is
     * what it takes of its parent, or a formula that needs more than the rating).
     */
    fun remaining(w: Element): Double? {
        val capacity = w.text("capacity")?.trim().orEmpty()
        val rating = w.text("rating")?.trim()?.toIntOrNull() ?: 0
        val min = w.text("minrating")?.trim()?.toIntOrNull() ?: 0
        val slash = capacity.indexOf("/[")
        val base = when {
            slash >= 0 -> number(capacity.substring(0, slash), rating, min)
            '[' in capacity -> return null
            else -> number(capacity, rating, min)
        } ?: return null
        val guid = w.text("guid")?.trim().orEmpty()
        val mount = w.text("hasmodularmount")?.trim().orEmpty()
        val plugged = w.child("children")?.children("cyberware").orEmpty().filter { c ->
            val plugs = c.text("plugsintomodularmount")?.trim().orEmpty()
            !(plugs.isNotEmpty() && plugs == mount) && c.text("parentid")?.trim().orEmpty() != guid
        }.sumOf { used(it.text("capacity").orEmpty(), it.text("rating")?.trim()?.toIntOrNull() ?: 0, it.text("minrating")?.trim()?.toIntOrNull() ?: 0) }
        val gear = w.child("gears")?.children("gear").orEmpty().filter { it.text("includedinparent")?.trim() != "True" }
            .sumOf { used(it.text("capacity").orEmpty(), it.text("rating")?.trim()?.toIntOrNull() ?: 0, 0) }
        return base - plugged - gear
    }
}
