package chummer.core.engine

import chummer.core.DataPack
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Qualities whose bonus gives critter powers (the Infected) and the one-number nodes added with them. */
class InfectedQualityTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun quality(name: String) = data.byId.entries.first { it.value.file == "qualities.xml" && it.value.element.tagName == "quality" && it.value.name == name }.key
    private fun human() = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key
    private fun karmaCharacter() = NewCharacter.createKarma(data, settings, NewCharacterRequest(name = "Test", metatypeId = human()))

    @Test
    fun anInfectedQualityBringsItsCritterPowersAndTakesThemBack() {
        val c = karmaCharacter()
        val ed = CharacterEditor(c, data, settings = settings)
        val q = ed.addQuality(quality("Infected: Bandersnatch"))
        val powers = c.root.child("critterpowers")!!.children("critterpower")
        assertEquals(listOf("Adaptive Coloration", "Allergy", "Dietary Requirement"), powers.map { it.text("name") })
        assertEquals("Sunlight, Mild", powers.first { it.text("name") == "Allergy" }.text("extra"))
        assertEquals(listOf("-1", "-1", "-1"), powers.map { it.text("grade") })
        val marks = Improvement.parseAll(c.root).filter { it.type == "CritterPower" && it.sourceName == q }
        assertEquals(powers.map { it.text("guid")?.trim() }.toSet(), marks.map { it.improvedName }.toSet())
        assertTrue(CharacterEditor(c, data, settings = settings).removeItem(q))
        assertTrue(c.root.child("critterpowers")?.children("critterpower").orEmpty().isEmpty())
        assertTrue(Improvement.parseAll(c.root).none { it.source == "CritterPower" || it.type == "CritterPower" })
    }

    @Test
    fun theHandlersKnowTheNodesThatUsedToBeFlagged() {
        for (n in listOf("critterpowers", "nuyenamt", "knowledgeskillpoints", "availability", "newspellkarmacost", "knowledgeskillkarmacostmin", "attributekarmacost", "weaponaccuracy"))
            assertTrue(n, BonusHandlers.knows(n))
        val bad = QualityCatalog.list(data).filter { it.name == "Infected: Bandersnatch" }.single()
        assertTrue(bad.unsupported.toString(), "critterpowers" !in bad.unsupported)
    }
}
