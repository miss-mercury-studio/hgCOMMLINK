package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.child
import chummer.core.children
import chummer.core.text

/**
 * A character as the JSON that Roll20's Shadowrun 5e character sheets import ("Shadowrun5th" and "Shadowrun5thEdition" in
 * Roll20's community sheet repository). Roll20 has no import file of its own: both sheets read Chummer's "Export JSON", which is
 * Chummer's print XML converted to JSON (`characters.character...`). There is no published schema, so this writes the fields
 * those importers read, with Chummer's names, values as text (as the XML conversion gives them) and its layout:
 *
 * - a repeated XML element becomes an array and a single one an object (the importers test `.length > 1`), so a list of one is an
 *   object and an empty list is left out;
 * - an empty element is null;
 * - the character has two `attributes` elements (a number, then the block with the attribute list), so `attributes` is an array and
 *   the first sheet reads the block as `attributes[1]`, with BOD first and WIL eighth.
 *
 * All the numbers come from [Sheet], so they are the ones the app shows. Not written yet: gear, weapons, armor, vehicles, cyberware,
 * contacts, total karma and street cred.
 */
object Roll20Export {
    fun json(c: CharacterFile, sheet: Sheet): String = Json.write(map(c, sheet))

    internal fun map(c: CharacterFile, sheet: Sheet): Map<String, Any?> {
        val r = c.root
        fun flag(tag: String) = if (r.text(tag)?.trim().equals("True", true)) "True" else "False"
        fun attr(n: String) = sheet.attributes.firstOrNull { it.name == n }?.total ?: 0
        val ch = linkedMapOf<String, Any?>()
        ch["alias"] = text(sheet.alias.ifBlank { sheet.name })
        ch["name"] = text(sheet.name)
        ch["metatype"] = text(sheet.metatype)
        for (t in listOf("sex", "age", "height", "weight", "playername")) ch[t] = text(r.text(t))
        ch["karma"] = sheet.karma
        ch["nuyen"] = sheet.nuyen
        ch["initdice"] = sheet.initiativeDice.toString()
        ch["initbonus"] = (sheet.initiativeValue - sheet.damage.wound - attr("REA") - attr("INT")).toString()
        sheet.astralInitiative?.let { ch["astralinitdice"] = it.dice.toString() }
        ch["physicalcm"] = sheet.physicalCM.toString()
        ch["stuncm"] = sheet.stunCM.toString()
        ch["cmoverflow"] = sheet.cmOverflow.toString()
        ch["cmthreshold"] = sheet.damage.threshold.toString()
        ch["limitphysical"] = sheet.limits.physical.toString()
        ch["limitmental"] = sheet.limits.mental.toString()
        ch["limitsocial"] = sheet.limits.social.toString()
        ch["limitastral"] = sheet.limits.astral.toString()
        for (t in listOf("magician", "adept", "technomancer")) ch[t] = flag(t)
        if (sheet.magic != null && flag("magician") == "True") {
            // The first sheet takes the second attribute named here as the drain attribute.
            val drain = r.child("tradition")?.text("drain").orEmpty().replace("{", "").replace("}", "").ifBlank { "WIL + LOG" }
            ch["tradition"] = mapOf("name" to text(sheet.magic.tradition), "drainattributes" to drain)
        }
        ch["attributes"] = listOf(
            "0",
            mapOf(
                "attributecategory_english" to "Standard",
                "attribute" to one(sheet.attributes.map {
                    mapOf(
                        "name" to it.name, "name_english" to it.name,
                        "base" to it.value.toString(), "total" to it.total.toString(), "max" to it.maximum.toString(),
                    )
                }),
            ),
        )
        ch["skills"] = mapOf("skill" to one(skills(c, sheet)))
        ch["qualities"] = one(qualities(c))?.let { mapOf("quality" to it) }
        ch["spells"] = one(spells(sheet))?.let { mapOf("spell" to it) }
        return mapOf("characters" to mapOf("character" to ch.filterValues { it != null }))
    }

    private fun skills(c: CharacterFile, sheet: Sheet): List<Map<String, Any?>> {
        val rows = c.skills()
        fun spec(name: String, knowledge: Boolean) =
            text(rows.firstOrNull { it.name == name && it.isKnowledge == knowledge }?.specializations?.joinToString(", "))
        fun category(name: String) = rows.firstOrNull { it.name == name && !it.isKnowledge }?.category.orEmpty()
        val attrs = sheet.attributes.associate { it.name to it.total }
        val active = sheet.activeSkills.map { s ->
            skill(s.name, category(s.name), s.attribute, s.rating, s.pool, attrs[s.attribute] ?: 0, spec(s.name, false), false, s.name.startsWith("Exotic "))
        }
        val knowledge = sheet.knowledge.map { k ->
            val attribute = SkillEngine.knowledgeAttribute(k.type)
            // A native language has no rating and no dice pool.
            val pool = if (k.native) 0 else k.pool
            skill(k.name, k.type, attribute, if (k.native) 0 else k.rating, pool, if (k.native) 0 else attrs[attribute] ?: 0, spec(k.name, true), true, false)
        }
        return active + knowledge
    }

    private fun skill(
        name: String, category: String, attribute: String, rating: Int, total: Int, attributeMod: Int, spec: String?, knowledge: Boolean, exotic: Boolean,
    ) = mapOf(
        "name" to name, "name_english" to name,
        "skillcategory" to text(category), "skillcategory_english" to text(category),
        "knowledge" to if (knowledge) "True" else "False", "exotic" to if (exotic) "True" else "False",
        "rating" to rating.toString(), "total" to total.toString(), "attributemod" to attributeMod.toString(),
        "attribute" to attribute, "spec" to spec,
    )

    private fun qualities(c: CharacterFile): List<Map<String, Any?>> =
        c.root.child("qualities")?.children("quality").orEmpty().map { q ->
            val type = q.text("qualitytype")?.trim().orEmpty()
            mapOf(
                "name" to q.text("name")?.trim().orEmpty(), "name_english" to q.text("name")?.trim().orEmpty(),
                "extra" to text(q.text("extra")), "qualitytype_english" to type,
                "bp" to (q.text("bp")?.trim()?.ifEmpty { null } ?: "0"), "notes" to text(q.text("notes")),
            )
        }

    private fun spells(sheet: Sheet): List<Map<String, Any?>> {
        val magic = sheet.magic ?: return emptyList()
        fun pool(skill: String) = sheet.activeSkills.firstOrNull { it.name == skill }?.pool ?: 0
        return magic.spells.map { s ->
            val ritual = s.category == "Rituals"
            mapOf(
                "name" to s.name, "type" to text(s.type), "category" to s.category, "category_english" to s.category,
                "range" to text(s.range), "duration" to text(s.duration), "dv" to s.dv,
                "alchemy" to if (s.alchemical) "True" else "False",
                // The sheet shows the pool minus the skill's own total as the spell's bonus, so the pool is the skill's.
                "dicepool" to pool(if (ritual) "Ritual Spellcasting" else if (s.alchemical) "Alchemy" else "Spellcasting").toString(),
            )
        }
    }

    private fun text(s: String?) = s?.trim()?.ifEmpty { null }

    /** One item is an object and several an array, as Chummer's XML-to-JSON conversion writes them; none is null. */
    private fun one(items: List<Any?>): Any? = when (items.size) { 0 -> null; 1 -> items[0]; else -> items }

    /** Just enough JSON to write the export. */
    internal object Json {
        fun write(v: Any?): String = StringBuilder().also { put(it, v, 0) }.toString()

        private fun put(sb: StringBuilder, v: Any?, depth: Int) {
            val pad = "  ".repeat(depth + 1)
            when (v) {
                null -> sb.append("null")
                is String -> quote(sb, v)
                is Map<*, *> -> {
                    sb.append("{\n")
                    v.entries.forEachIndexed { i, e ->
                        sb.append(pad); quote(sb, e.key.toString()); sb.append(": "); put(sb, e.value, depth + 1)
                        sb.append(if (i < v.size - 1) ",\n" else "\n")
                    }
                    sb.append("  ".repeat(depth)).append('}')
                }
                is List<*> -> {
                    sb.append("[\n")
                    v.forEachIndexed { i, e -> sb.append(pad); put(sb, e, depth + 1); sb.append(if (i < v.size - 1) ",\n" else "\n") }
                    sb.append("  ".repeat(depth)).append(']')
                }
                else -> quote(sb, v.toString())
            }
        }

        private fun quote(sb: StringBuilder, s: String) {
            sb.append('"')
            for (ch in s) when {
                ch == '"' -> sb.append("\\\"")
                ch == '\\' -> sb.append("\\\\")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch < ' ' -> sb.append("\\u%04x".format(ch.code))
                else -> sb.append(ch)
            }
            sb.append('"')
        }
    }
}
