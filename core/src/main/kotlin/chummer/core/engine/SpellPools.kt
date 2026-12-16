package chummer.core.engine

import chummer.core.GameData
import chummer.core.child
import chummer.core.children
import org.w3c.dom.Element

/**
 * The dice pool for casting one spell, a port of Chummer's `Spell.DicePool`: the pool of the skill the spell's
 * category uses (Spellcasting, Ritual Spellcasting, Artificing; Alchemy for a preparation), plus 2 when the skill has a
 * specialization named after the category, plus the improvements for the category (`SpellCategory`, for example a power
 * focus) and for the spell itself (`SpellDicePool`).
 *
 * Not covered: the Unarmed Combat pool of a barehanded adept, skills swapped by `ReplaceSkillSpell`, the rule that
 * only the strongest focus counts toward one test, and specialization improvements beyond the plain +2.
 */
object SpellPools {
    /** The name of the skill [category] is cast with, from the `categories` list of spells.xml, or null when the data does not say. */
    fun skillFor(data: GameData, spellSourceId: String, category: String, alchemical: Boolean): String? {
        val root = data[spellSourceId]?.element?.parentNode?.parentNode as? Element
        val node = root?.child("categories")?.children("category")?.firstOrNull { it.textContent.trim() == category } ?: return null
        val alchemy = node.getAttribute("alchemicalskill").takeIf { alchemical && it.isNotEmpty() }
        return alchemy ?: node.getAttribute("useskill").takeIf { it.isNotEmpty() }
    }

    /**
     * The casting pool, or null when the skill is unknown, switched off or not on the character.
     * [specializations] are the specializations the character has in that skill.
     */
    fun pool(skill: SkillResult?, specializations: List<String>, improvements: ImprovementSet, spellName: String, spellSourceId: String, category: String): Int? {
        if (skill == null || !skill.enabled) return null
        val spec = if (specializations.any { it.equals(category, true) }) 2 else 0
        val byCategory = improvements.valueOf("SpellCategory", category)
        val bySpell = improvements.valueOf("SpellDicePool", spellName) + if (spellSourceId.isNotEmpty()) improvements.valueOf("SpellDicePool", spellSourceId) else 0.0
        return skill.pool + spec + standardRound(byCategory + bySpell)
    }
}
