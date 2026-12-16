package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.DataPack
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A pair of ware gives its pair bonus only when both sides are installed, and loses it when one goes. Needs only Chummer's public data. */
class WarePairBonusTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun meta(name: String) = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == name }.key
    private fun id(file: String, name: String) = data.byId.entries.first { it.value.file == file && it.value.name == name && it.value.element.child("pairbonus") != null }.key
    private fun character(): CharacterFile =
        NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = meta("Human")), PriorityChoice("C", "B", "E", "D", "A", "Mundane", true))

    private fun pairImprovements(c: CharacterFile, guid: String? = null) =
        c.root.child("improvements")!!.children("improvement").filter { val s = it.text("sourcename").orEmpty(); if (guid == null) s.endsWith("Pair") else s.equals(guid + "Pair", true) }

    @Test
    fun cyberfinsGiveTheirPairBonusOnlyWhenBothAreInstalled() {
        val c = character()
        val ed = CyberwareEditor(c, data)
        val fins = id("cyberware.xml", "Cyberfins (Hands)")
        val first = ed.add(fins)
        assertEquals("one fin is no pair", 0, pairImprovements(c).size)
        val second = ed.add(fins)
        val both = pairImprovements(c)
        assertTrue("the pair should give its bonus", both.isNotEmpty())
        assertEquals("the pair counts once", true, both.all { it.text("sourcename").equals(second + "Pair", true) })
        ed.add(fins)
        assertEquals("a third fin changes nothing", both.size, pairImprovements(c).size)
        ed.remove(first)
        // The two left (the second and third) are a pair again.
        assertEquals(both.size, pairImprovements(c).size)
        ed.remove(second)
        assertEquals("one fin left is no pair", 0, pairImprovements(c).size)
    }

    @Test
    fun bonusGoesWhenOneSideIsSold() {
        val c = character()
        val ed = CyberwareEditor(c, data)
        val fins = id("cyberware.xml", "Cyberfins (Hands)")
        val a = ed.add(fins)
        ed.add(fins)
        ed.remove(a)
        assertEquals(0, pairImprovements(c).size)
    }
}
