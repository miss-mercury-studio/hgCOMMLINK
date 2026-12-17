package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.CharacterIo
import chummer.core.DataPack
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** Pair bonuses (Cyberfins, Hand and Foot Webbing) need both sides, go when one is removed, and survive a save and reload. */
class PairBonusRoundTripTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun meta(name: String) = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == name }.key
    private fun ware(file: String, name: String) = data.byId.entries.first { it.value.file == file && it.value.name == name && it.value.element.child("pairbonus") != null }.key
    private fun character(): CharacterFile =
        NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = meta("Human")), PriorityChoice("C", "B", "E", "D", "A", "Mundane", true))

    private fun pairImprovements(c: CharacterFile) =
        c.root.child("improvements")!!.children("improvement").filter { it.text("sourcename").orEmpty().endsWith("Pair", true) }

    private fun reload(c: CharacterFile): CharacterFile {
        val out = ByteArrayOutputStream()
        CharacterIo.write(c, out)
        return CharacterIo.read(ByteArrayInputStream(out.toByteArray()))
    }

    private fun check(file: String, name: String) {
        val c = character()
        val ed = CyberwareEditor(c, data)
        val id = ware(file, name)
        val first = ed.add(id)
        assertEquals("one side is no pair", 0, pairImprovements(c).size)
        assertEquals("one side survives a reload with no bonus", 0, pairImprovements(reload(c)).size)
        val second = ed.add(id)
        val both = pairImprovements(c).size
        assertTrue("both sides give the bonus", both > 0)
        val back = reload(c)
        assertEquals("the bonus survives writing and reading", both, pairImprovements(back).size)
        // The reloaded character still takes the bonus off when a side is removed.
        assertTrue(CyberwareEditor(back, data).remove(first))
        assertEquals(0, pairImprovements(back).size)
        assertEquals("the original is unchanged by that", both, pairImprovements(c).size)
        assertTrue(ed.remove(second))
        assertEquals(0, pairImprovements(c).size)
    }

    @Test fun cyberfinsPairSurvivesReload() = check("cyberware.xml", "Cyberfins (Hands)")

    @Test fun cyberfinsFeetPairSurvivesReload() = check("cyberware.xml", "Cyberfins (Feet)")

    @Test fun handWebbingPairSurvivesReload() = check("bioware.xml", "Hand and Foot Webbing (Hands)")
}
