package chummer.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The weapon dice pool, on small hand-written weapons (no private files needed). The rules follow Chummer's `Weapon.GetDicePool`: the weapon's
 * skill pool, plus category and weapon-specific bonus dice, plus +2 when a specialization names the weapon, its category or its `spec` / `spec2`.
 */
class WeaponPoolTest {
    private fun weapon(name: String, category: String, extra: String = "", guid: String = "w1") =
        "<weapon><guid>$guid</guid><name>$name</name><category>$category</category><type>Ranged</type><damage>8P</damage><ap>-1</ap><accuracy>6</accuracy><rc>0</rc><conceal>0</conceal>$extra</weapon>"

    private fun improvement(type: String, name: String, value: Int) = Improvement(
        type, "Quality", name, "", "", value.toDouble(), 0.0, 0.0, 0.0, 0.0, 1.0, false, true, false, "",
    )

    private fun totals(weapons: String, skills: Map<String, WeaponSkill>, improvements: List<Improvement> = emptyList()): List<WeaponTotals> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse("<character><weapons>$weapons</weapons></character>".byteInputStream())
        return WeaponEngine(doc.documentElement, ImprovementSet(improvements, true), 5, 5, skills = skills).all()
    }

    @Test
    fun theSkillPoolIsUsedForTheWeaponsCategory() {
        val skills = mapOf("Automatics" to WeaponSkill(10), "Pistols" to WeaponSkill(7))
        val t = totals(weapon("AK-97", "Assault Rifles") + weapon("Colt", "Holdouts", guid = "w2"), skills)
        assertEquals(10, t[0].pool); assertEquals("Automatics", t[0].poolSkill)
        assertEquals(7, t[1].pool); assertEquals("Pistols", t[1].poolSkill)
    }

    @Test
    fun noPoolWithoutTheSkillOrForACyberlimbWeapon() {
        assertNull(totals(weapon("AK-97", "Assault Rifles"), emptyMap())[0].pool)
        assertNull(totals(weapon("Gun", "Assault Rifles", "<cyberware>True</cyberware>"), mapOf("Automatics" to WeaponSkill(10)))[0].pool)
    }

    @Test
    fun theWeaponsOwnSkillAndExoticKindDecideTheSkill() {
        val skills = mapOf("Exotic Ranged Weapon (Laser Weapons)" to WeaponSkill(6, exotic = true), "Heavy Weapons" to WeaponSkill(5), "Throwing Weapons" to WeaponSkill(4))
        val t = totals(
            weapon("Laser", "Laser Weapons") + weapon("Launcher", "Grenade Launchers", "<useskill>Heavy Weapons</useskill>", "w2") +
                weapon("Knife", "Throwing Weapons", "<useskill>Throwing Weapons</useskill>", "w3"),
            skills,
        )
        assertEquals(listOf(6, 5, 4), t.map { it.pool })
    }

    @Test
    fun aSpecializationNamingTheWeaponItsCategoryOrItsSpecAddsTwo() {
        fun pool(specs: List<String>, extra: String = "", disabled: Boolean = false) =
            totals(weapon("AK-97", "Assault Rifles", extra), mapOf("Automatics" to WeaponSkill(10, specs, disabled)))[0].pool
        assertEquals(12, pool(listOf("AK-97")))
        assertEquals(12, pool(listOf("Assault Rifles")))
        assertEquals(12, pool(listOf("Machine Guns"), "<spec>Machine Guns</spec>"))
        assertEquals(10, pool(listOf("Carbines")))
        assertEquals(10, pool(listOf("AK-97"), disabled = true))
    }

    @Test
    fun bonusDiceForTheCategoryOrThisWeaponAreAdded() {
        val t = totals(
            weapon("AK-97", "Assault Rifles") + weapon("Colt", "Holdouts", guid = "w2"),
            mapOf("Automatics" to WeaponSkill(10), "Pistols" to WeaponSkill(7)),
            listOf(improvement("WeaponCategoryDice", "Assault Rifles", 1), improvement("WeaponSpecificDice", "w2", 2)),
        )
        assertEquals(11, t[0].pool)
        assertEquals(9, t[1].pool)
    }
}
