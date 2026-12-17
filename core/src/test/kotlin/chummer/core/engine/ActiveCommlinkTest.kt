package chummer.core.engine

import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Choosing the active commlink, which Matrix initiative is read from. Needs only Chummer's public data. */
class ActiveCommlinkTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun id(file: String, tag: String, name: String) = data.byId.entries.first { it.value.file == file && it.value.element.tagName == tag && it.value.name == name }.key

    @Test
    fun onlyOneCommlinkIsActiveAndMatrixInitiativeFollowsIt() {
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = id("metatypes.xml", "metatype", "Human")), PriorityChoice("C", "B", "E", "D", "A", "Mundane", true))
        val ed = GearEditor(c, data, settings)
        val link = ed.addGear(id("gear.xml", "gear", "Meta Link"))
        val deck = ed.addGear(id("gear.xml", "gear", "Erika MCD-1"))
        val license = ed.addGear(id("gear.xml", "gear", "Fake License"), rating = 1)
        assertNull("nothing is active yet", Sheet.build(c, data, settings).matrixInitiative)

        assertTrue(ed.setActiveCommlink(link, true))
        val first = Sheet.build(c, data, settings)
        assertNotNull(first.matrixInitiative)
        assertEquals("Meta Link", first.matrixInitiative!!.commlink)
        assertEquals(listOf(true, false), first.sections.gear.filter { it.commlink }.sortedBy { it.name != "Meta Link" }.map { it.active })

        assertTrue(ed.setActiveCommlink(deck, true))
        val second = Sheet.build(c, data, settings)
        assertEquals("Erika MCD-1", second.matrixInitiative!!.commlink)
        assertEquals("choosing one turns the other off", 1, second.sections.gear.count { it.active })

        assertTrue(ed.setActiveCommlink(deck, false))
        assertNull(Sheet.build(c, data, settings).matrixInitiative)

        assertFalse("a licence is not a commlink", ed.setActiveCommlink(license, true))
        assertFalse(Sheet.build(c, data, settings).sections.gear.first { it.name == "Fake License" }.commlink)
        assertFalse(ed.setActiveCommlink("no-such-guid", true))
    }
}
