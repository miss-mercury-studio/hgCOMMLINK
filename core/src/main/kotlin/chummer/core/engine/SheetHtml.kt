package chummer.core.engine

/**
 * Renders a calculated [Sheet] as one self-contained HTML page (inline style, no scripts, no external files) for
 * saving, sharing or printing from a browser (a browser's "Print" can make a PDF of it). It only formats what the
 * sheet already holds; no rules live here. Every value that came from a character file is escaped.
 */
object SheetHtml {
    fun escape(s: String): String = buildString(s.length) {
        for (ch in s) when (ch) {
            '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;")
            '"' -> append("&quot;"); '\'' -> append("&#39;"); else -> append(ch)
        }
    }

    fun render(s: Sheet): String {
        val out = StringBuilder()
        fun e(v: Any?) = escape(v?.toString().orEmpty())
        fun h(title: String) { out.append("<h2>").append(e(title)).append("</h2>\n") }
        fun table(head: List<String>, rows: List<List<Any?>>) {
            if (rows.isEmpty()) return
            out.append("<table><tr>")
            head.forEach { out.append("<th>").append(e(it)).append("</th>") }
            out.append("</tr>\n")
            for (r in rows) {
                out.append("<tr>")
                r.forEach { out.append("<td>").append(e(it)).append("</td>") }
                out.append("</tr>\n")
            }
            out.append("</table>\n")
        }
        fun para(text: String) { if (text.isNotBlank()) out.append("<p>").append(e(text).replace("\n", "<br>")).append("</p>\n") }

        val title = s.alias.ifBlank { s.name }.ifBlank { "Character" }
        out.append("<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">\n")
        out.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
        out.append("<title>").append(e(title)).append("</title>\n<style>").append(STYLE).append("</style></head><body>\n")
        out.append("<h1>").append(e(title)).append("</h1>\n")
        val sub = listOf(
            s.name.takeIf { s.alias.isNotBlank() && it.isNotBlank() },
            s.metatype.takeIf { it.isNotBlank() },
            s.buildMethod.takeIf { it.isNotBlank() }?.let { "$it build" },
            if (s.isCareer) "Career" else "Creation",
        ).filterNotNull().joinToString(" | ")
        para(sub)
        para(listOf("Karma ${s.karma}", "Nuyen ${s.nuyen}", "Essence ${"%.2f".format(java.util.Locale.ROOT, s.essence)}").joinToString(" | "))

        h("Attributes")
        table(listOf("Attribute", "Value", "Maximum"), s.attributes.map { listOf(it.name, it.total, it.maximum) })
        h("Derived")
        table(
            listOf("Figure", "Value"),
            buildList {
                add(listOf("Limits (physical / mental / social / astral)", "${s.limits.physical} / ${s.limits.mental} / ${s.limits.social} / ${s.limits.astral}"))
                add(listOf("Initiative", "${s.initiativeValue} + ${s.initiativeDice}D6"))
                s.astralInitiative?.let { add(listOf("Astral initiative", "${it.value} + ${it.dice}D6")) }
                add(listOf("Condition monitor (physical / stun / overflow)", "${s.physicalCM} / ${s.stunCM} / ${s.cmOverflow}"))
                add(listOf("Armor", s.armor.general))
                add(listOf("Soak", s.soak))
                add(listOf("Lift / carry", "${s.liftWeight} / ${s.carryWeight}"))
                if (s.movement.isNotBlank()) add(listOf("Movement", s.movement))
                s.pools.forEach { add(listOf(it.first, it.second)) }
            },
        )

        val active = s.activeSkills.filter { it.enabled }
        h("Active skills")
        table(
            listOf("Skill", "Attribute", "Rating", "Pool"),
            active.map { sk -> listOf(sk.name, sk.attribute, sk.rating, if (sk.rating == 0 && !sk.canDefault) "no default" else sk.pool) },
        )
        h("Knowledge and languages")
        table(listOf("Skill", "Type", "Rating"), s.knowledge.map { listOf(it.name, it.type, if (it.native) "N" else it.rating) })

        h("Qualities")
        table(listOf("Quality", "Kind"), s.qualities.map { listOf(it.name + if (it.extra.isNotBlank()) " (${it.extra})" else "", if (it.positive) "Positive" else "Negative") })

        s.magic?.let { m ->
            h("Magic")
            para("Tradition: ${m.tradition}")
            table(listOf("Spell", "Category", "Type", "Range", "Duration", "Drain"), m.spells.map { listOf(it.name, it.category, it.type, it.range, it.duration, it.dv) })
        }
        s.complexForms?.let { cf ->
            val rows = cf.forms.map { listOf(it.name) }
            if (rows.isNotEmpty()) { h("Complex forms"); table(listOf("Complex form"), rows) }
        }

        val sec = s.sections
        h("Weapons")
        table(
            listOf("Weapon", "Damage", "AP", "Mode", "RC", "Ammo", "Acc", "Conceal"),
            sec.weapons.map { listOf(it.name, it.damage, it.ap, it.mode, it.rc, it.ammo, it.accuracy, it.conceal) },
        )
        h("Armor")
        table(
            listOf("Armor", "Rating", "Set", "Worn"),
            sec.armorSets.flatMap { set -> set.items.map { listOf(it.name, it.value, set.name, if (it.equipped) "yes" else "no") } },
        )
        h("Cyberware and bioware")
        fun ware(l: List<SheetSections.WareLine>, depth: Int): List<List<Any?>> = l.flatMap {
            listOf(listOf("\u00A0\u00A0".repeat(depth) + it.name, it.grade, it.rating, "%.2f".format(java.util.Locale.ROOT, it.essence))) + ware(it.children, depth + 1)
        }
        table(listOf("Item", "Grade", "Rating", "Essence"), ware(sec.ware, 0))
        h("Gear")
        table(listOf("Item", "Category", "Qty", "Rating"), sec.gear.map { listOf(it.name + if (it.extra.isNotBlank()) " (${it.extra})" else "", it.category, it.quantity, it.rating) })
        h("Vehicles")
        table(listOf("Vehicle", "Category", "Figures"), sec.vehicles.map { listOf(it.name, it.category, it.stats) })
        h("Contacts")
        table(listOf("Contact", "Type", "Connection", "Loyalty", "Notes"), sec.contacts.map { listOf(it.name, it.type, it.connection, it.loyalty, it.notes) })
        h("Lifestyles")
        table(listOf("Lifestyle", "Type", "Monthly"), sec.lifestyles.map { listOf(it.name, it.type, it.monthly) })
        h("Martial arts")
        table(listOf("Style", "Techniques"), sec.martialArts.map { listOf(it.name, it.techniques.joinToString(", ") { t -> t.second }) })
        if (sec.notes.isNotBlank()) { h("Notes"); para(sec.notes) }

        out.append("<footer>Exported from hgCOMMLINK. Numbers are calculated by the app; check them against Chummer before play.</footer>\n</body></html>\n")
        return out.toString()
    }

    private const val STYLE = "body{font-family:sans-serif;max-width:50em;margin:1em auto;padding:0 1em;color:#111}" +
        "h1{margin-bottom:.2em}h2{border-bottom:2px solid #333;margin-top:1.4em;font-size:1.1em;text-transform:uppercase}" +
        "table{border-collapse:collapse;width:100%;margin:.4em 0}th,td{border:1px solid #bbb;padding:.2em .5em;text-align:left;font-size:.9em}" +
        "th{background:#eee}footer{margin-top:2em;font-size:.8em;color:#666}@media print{h2{break-after:avoid}tr{break-inside:avoid}}"
}
