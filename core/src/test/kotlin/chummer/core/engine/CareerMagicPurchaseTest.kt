package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.DataPack
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.data.CustomDataLocator
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A finished character learning a spell or a preparation with karma, and what the core editors still let through for free in career. */
class CareerMagicPurchaseTest {
    private val src = File(System.getProperty("chummer.src"))
    private val ref = File(System.getProperty("chummer.reference"))
    private val campaign = File(ref, "Viper_career")
    private fun viper() = CharacterIo.readFile(File(ref, "Viper_career.chum5"))
    private val settings by lazy {
        CharacterSettings.find(viper().root.text("settings").orEmpty(), File(src, "Chummer/data/settings.xml"), listOf(File(campaign, "settings")))
    }
    private val data by lazy {
        val dirs = CustomDataLocator(listOf(File(src, "Chummer/customdata"), File(campaign, "customdata"))).resolve(settings.customData)
        DataPack.load(File(src, "Chummer/data"), dirs.dirs)
    }
    private fun spell(name: String) = data.byId.entries.first { it.value.file == "spells.xml" && it.value.element.tagName == "spell" && it.value.name == name }.key
    private fun spellRows(c: chummer.core.CharacterFile) = c.root.child("spells")?.children("spell").orEmpty()

    @Test
    fun learningASpellChargesKarmaLogsItAndUndoRestores() {
        val c = viper()
        val adv = CareerAdvancement(c, data, settings)
        adv.log.manualKarma(50, "Test reward")
        val id = spell("Ball Lightning")
        val cost = adv.spellCost(id)!!
        val karma = adv.log.karma
        val entries = adv.log.entries().size
        val guid = adv.addSpell(id)!!
        assertEquals(karma - cost, adv.log.karma)
        assertEquals(entries + 1, adv.log.entries().size)
        val e = adv.log.entries().last()
        assertEquals(-cost.toDouble(), e.amount, 0.001)
        assertEquals("AddSpell", e.undoKind)
        assertEquals(guid, e.objectId)
        assertTrue(e.reason.contains("Ball Lightning"))
        assertEquals("False", spellRows(c).first { it.text("guid")?.trim() == guid }.text("alchemical")?.trim())
        assertTrue(adv.log.balanced())
        assertTrue(adv.log.undo(e.guid))
        assertEquals(karma, adv.log.karma)
        assertEquals(entries, adv.log.entries().size)
        assertTrue(spellRows(c).none { it.text("guid")?.trim() == guid })
        assertTrue(adv.log.balanced())
    }

    @Test
    fun learningAPreparationIsAlchemicalAndUndoable() {
        val c = viper()
        val adv = CareerAdvancement(c, data, settings)
        adv.log.manualKarma(50, "Test reward")
        val id = spell("Ball Lightning")
        val cost = adv.spellCost(id, alchemical = true)!!
        val karma = adv.log.karma
        val guid = adv.addSpell(id, alchemical = true)!!
        assertEquals(karma - cost, adv.log.karma)
        assertEquals("True", spellRows(c).first { it.text("guid")?.trim() == guid }.text("alchemical")?.trim())
        assertTrue(adv.log.undo(adv.log.entries().last().guid))
        assertEquals(karma, adv.log.karma)
        assertTrue(spellRows(c).none { it.text("guid")?.trim() == guid })
    }

    @Test
    fun aSpellIsRefusedWhenKarmaIsShort() {
        val c = viper()
        val adv = CareerAdvancement(c, data, settings)
        val id = spell("Ball Lightning")
        val cost = adv.spellCost(id)!!
        // Leave one karma short of the price.
        val spend = adv.log.karma - (cost - 1)
        if (spend > 0) adv.log.manualKarma(-spend, "Test spend") else adv.log.manualKarma(-spend, "Test reward")
        assertEquals(cost - 1, adv.log.karma)
        val rows = spellRows(c).size
        val entries = adv.log.entries().size
        assertNull(adv.addSpell(id))
        assertNull(adv.addSpell(id, alchemical = true))
        assertEquals(cost - 1, adv.log.karma)
        assertEquals(rows, spellRows(c).size)
        assertEquals(entries, adv.log.entries().size)
    }

    /**
     * Finding: the app hides the adept power and A.I. program controls in career, but the core editors still add and remove them for free
     * (no karma, no log entry). This documents the current behavior; the app is the only guard.
     */
    @Test
    fun coreStillAddsAndRemovesAdeptPowersAndAiProgramsForFreeInCareer() {
        val c = viper()
        val adv = CareerAdvancement(c, data, settings)
        val log = adv.log
        val karma = log.karma
        val entries = log.entries().size

        val program = adv.aiPrograms().options().first { !it.advanced && it.needs.isEmpty() }
        val pg = adv.aiPrograms().add(program.id)
        assertNotNull("the program editor adds without karma in career", pg)
        assertEquals(karma, log.karma)
        assertEquals(entries, log.entries().size)
        assertTrue(adv.aiPrograms().remove(pg!!))
    }

    @Test
    fun coreStillRemovesAndReAddsAdeptPowersForFreeInCareer() {
        val c = CharacterIo.readFile(src.walkTopDown().first { it.name == "Wesson.chum5" })
        val s = CharacterSettings.find(c.root.text("settings").orEmpty(), File(src, "Chummer/data/settings.xml"))
        val log = ExpenseLog(c, data, s)
        val karma = log.karma
        val entries = log.entries().size
        val ed = CharacterEditor(c, data, settings = s)
        val row = c.root.child("powers")!!.children("power").first()
        val guid = row.text("guid")!!.trim()
        val name = row.text("name")!!.trim()
        assertTrue("the power editor removes without a log entry in career", ed.removePower(guid))
        assertFalse(c.root.child("powers")!!.children("power").any { it.text("guid")?.trim() == guid })
        val id = data.byId.entries.first { it.value.file == "powers.xml" && it.value.element.tagName == "power" && it.value.name == name }.key
        val again = ed.addPower(id, rating = 1)
        assertTrue(c.root.child("powers")!!.children("power").any { it.text("guid")?.trim() == again })
        assertEquals(karma, log.karma)
        assertEquals(entries, log.entries().size)
    }

    @Test
    fun theCareerProgramPurchaseChargesKarmaAndUndoes() {
        val c = viper()
        val adv = CareerAdvancement(c, data, settings)
        adv.log.manualKarma(50, "Test reward")
        val program = adv.aiPrograms().options().first { !it.advanced && it.needs.isEmpty() }
        val cost = adv.aiProgramCost(false)
        val karma = adv.log.karma
        assertNotNull(adv.addAiProgram(program.id))
        assertEquals(karma - cost, adv.log.karma)
        assertTrue(adv.log.undo(adv.log.entries().last().guid))
        assertEquals(karma, adv.log.karma)
        assertTrue(adv.aiPrograms().programs().isEmpty())
    }
}
