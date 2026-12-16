package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The drain resistance pool and the casting pool of each spell on the Magic section (`Tradition.DrainValue`, `Spell.DicePool`). */
class SpellPoolsTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun human() = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key
    private fun spell(category: String) = data.byId.entries.first { it.value.file == "spells.xml" && it.value.element.tagName == "spell" && it.value.element.getElementsByTagName("category").item(0).textContent.trim() == category }.key

    private fun magician(tradition: String? = null): CharacterFile {
        val t = PriorityTable(data).talents("B").first { it.value == "Magician" }
        val picks = if (t.pickCount > 0) PriorityTable(data).skillChoices(t).take(t.pickCount) else emptyList()
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = human()), PriorityChoice("E", "A", "B", "C", "D", "Magician", true, talentSkills = picks))
        val option = TraditionCatalog.list(data).let { l -> if (tradition == null) l.first() else l.first { it.name == tradition } }
        CharacterEditor(c, data, settings = settings).setTradition(option.id)
        return c
    }

    @Test
    fun drainPoolIsTheTraditionsAttributesPlusImprovements() {
        val c = magician("Hermetic")
        val s = Sheet.build(c, data, settings)
        fun attr(n: String) = s.attributes.first { it.name == n }.total
        val m = s.magic!!
        assertEquals("WIL + LOG", m.drainAttributes)
        assertEquals(attr("WIL") + attr("LOG"), m.drainPool)
        // Shamanic uses Charisma instead.
        val shaman = Sheet.build(magician("Shamanic"), data, settings)
        assertEquals("WIL + CHA", shaman.magic!!.drainAttributes)
        assertEquals(shaman.attributes.first { it.name == "WIL" }.total + shaman.attributes.first { it.name == "CHA" }.total, shaman.magic!!.drainPool)
    }

    @Test
    fun noTraditionMeansNoDrainPool() {
        val c = magician()
        c.root.removeChild(c.root.getElementsByTagName("tradition").item(0))
        assertNull(Sheet.build(c, data, settings).magic!!.drainPool)
    }

    @Test
    fun drainResistanceImprovementsAndBarelyWrittenExpressions() {
        val set = ImprovementSet(listOf(improvement("DrainResistance", "", 2.0)), true)
        val attrs = AttributeEngine.forSet(magician(), set, settings.toRuleSettings())
        val d = DerivedStats(set, attrs, 6.0, settings)
        val wil = attrs["WIL"]!!.totalValue; val log = attrs["LOG"]!!.totalValue
        assertEquals(wil + log + 2, d.drainResistance("{WIL} + {LOG}"))
        assertEquals(wil + log + 2, d.drainResistance("WIL + LOG"))
        assertNull(d.drainResistance(""))
        assertNull(d.drainResistance("Special"))
    }

    @Test
    fun aSpellsPoolIsItsSkillsPoolPlusSpellDice() {
        val c = magician()
        val id = spell("Combat")
        CharacterEditor(c, data, settings = settings).addSpell(id)
        val s = Sheet.build(c, data, settings)
        val line = s.magic!!.spells.single()
        assertEquals("Spellcasting", line.skill)
        assertEquals(s.activeSkills.first { it.name == "Spellcasting" }.pool, line.pool)
        // A preparation is cast with Alchemy; an enchantment with Artificing; a ritual with Ritual Spellcasting.
        assertEquals("Alchemy", SpellPools.skillFor(data, id, "Combat", alchemical = true))
        assertEquals("Artificing", SpellPools.skillFor(data, spell("Enchantments"), "Enchantments", false))
        assertEquals("Ritual Spellcasting", SpellPools.skillFor(data, spell("Rituals"), "Rituals", false))
        assertNotNull(line.pool)
    }

    @Test
    fun specializationAndImprovementsAddToThePool() {
        val skill = SkillResult("Spellcasting", "MAG", 4, 10, true, true, 12)
        val none = ImprovementSet(emptyList(), true)
        assertEquals(10, SpellPools.pool(skill, emptyList(), none, "Fireball", "id", "Combat"))
        assertEquals(12, SpellPools.pool(skill, listOf("Combat"), none, "Fireball", "id", "Combat"))
        assertEquals(10, SpellPools.pool(skill, listOf("Health"), none, "Fireball", "id", "Combat"))
        val set = ImprovementSet(listOf(improvement("SpellCategory", "Combat", 3.0), improvement("SpellDicePool", "Fireball", 1.0), improvement("SpellCategory", "Health", 5.0)), true)
        assertEquals(14, SpellPools.pool(skill, emptyList(), set, "Fireball", "id", "Combat"))
        assertEquals(13, SpellPools.pool(skill, emptyList(), set, "Ball Lightning", "id", "Combat"))
        // A disabled or missing skill gives no pool.
        assertNull(SpellPools.pool(skill.copy(enabled = false), emptyList(), set, "Fireball", "id", "Combat"))
        assertNull(SpellPools.pool(null, emptyList(), set, "Fireball", "id", "Combat"))
        assertTrue(true)
    }

    private fun improvement(type: String, name: String, value: Double) = Improvement(
        type, "Test", name, "", "", value, value, 0.0, 0.0, 0.0, 1.0, false, true, false, "",
    )
}
