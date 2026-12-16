package chummer.core.engine

import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Commlinks and decks on the Gear tab carry their Matrix figures. Needs only Chummer's public data. */
class GearMatrixFiguresTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun id(file: String, tag: String, name: String) = data.byId.entries.first { it.value.file == file && it.value.element.tagName == tag && it.value.name == name }.key

    @Test
    fun aLooseDeckAndCommlinkShowTheirFigures() {
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = id("metatypes.xml", "metatype", "Human")), PriorityChoice("C", "B", "E", "D", "A", "Mundane", true))
        val editor = GearEditor(c, data, settings)
        editor.addGear(id("gear.xml", "gear", "Erika MCD-1"))
        editor.addGear(id("gear.xml", "gear", "Meta Link"))
        editor.addGear(id("gear.xml", "gear", "Fake License"), rating = 1)
        val ev = EssenceEngine(ImprovementSet(Improvement.parseAll(c.root), true), data, true, 2, false)
        val lines = SheetSections.read(c, emptyList(), ev, data).gear.associateBy { it.name }
        val deck = lines.getValue("Erika MCD-1").matrix
        assertTrue(deck, deck.startsWith("Device ") && "Attack" in deck && "Data Processing" in deck && "Firewall" in deck)
        val link = lines.getValue("Meta Link").matrix
        assertTrue(link, "Device 1" in link && "Firewall 1" in link && "Attack 0" in link)
        assertEquals("other gear shows no figures", "", lines.getValue("Fake License").matrix)
    }
}
