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

/** Parts that come with a suite and that the data fixes the choice for (a side, a skill) are installed with that choice made. */
class ForcedPartsTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun human() = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key
    private fun ware(name: String) = data.byId.entries.first { it.value.file == "cyberware.xml" && it.value.name == name && it.value.element.tagName == "cyberware" }.key

    @Test
    fun suiteLimbsComeInstalledLeftAndRight() {
        val c = NewCharacter.createKarma(data, settings, NewCharacterRequest(name = "T", metatypeId = human()))
        val ed = CyberwareEditor(c, data)
        val suite = ed.findWare(ed.add(ware("Evo Freak"), "Standard"))!!
        val parts = suite.child("children")!!.children("cyberware")
        val arms = parts.filter { it.text("name") == "Obvious Lower Arm" }
        assertEquals(listOf("Left", "Right"), arms.map { it.text("forced") })
        assertEquals(listOf("Left", "Right"), arms.map { it.text("extra") })
        assertTrue(parts.any { it.text("name") == "Obvious Lower Leg" && it.text("forced") == "Right" })
    }

    @Test
    fun suiteReflexRecordersGetTheirSkill() {
        val c = NewCharacter.createKarma(data, settings, NewCharacterRequest(name = "T", metatypeId = human()))
        val ed = CyberwareEditor(c, data)
        val suite = ed.findWare(ed.add(ware("Sony Cybersystems Field Operative"), "Standard"))!!
        val recorders = suite.child("children")!!.children("cyberware").filter { it.text("name") == "Reflex Recorder" }
        assertEquals(listOf("Locksmith", "Pistols"), recorders.map { it.text("extra") })
        val skills = c.root.child("improvements")!!.children("improvement").filter { it.text("improvedname") in setOf("Locksmith", "Pistols") }
        assertEquals(2, skills.size)
    }
}
