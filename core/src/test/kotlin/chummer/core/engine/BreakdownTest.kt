package chummer.core.engine

import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The "how is this number made up" breakdowns agree with the numbers the sheet shows. */
class BreakdownTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }

    private fun sheet(): Sheet {
        val human = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "Test", metatypeId = human), PriorityChoice("E", "A", "B", "C", "D", "Magician", true))
        return Sheet.build(c, data, settings)
    }

    @Test
    fun totalsMatchTheSheet() {
        val s = sheet()
        val b = s.breakdowns
        assertEquals(s.initiativeValue, b["Initiative"]!!.total)
        assertEquals(s.physicalCM, b["Physical"]!!.total)
        assertEquals(s.stunCM, b["Stun"]!!.total)
        assertEquals(s.soak, b["Soak"]!!.total)
        assertEquals(s.limits.physical, b["Limit Physical"]!!.total)
        assertEquals(s.limits.mental, b["Limit Mental"]!!.total)
        assertEquals(s.limits.social, b["Limit Social"]!!.total)
    }

    @Test
    fun wholeNumberLinesAddUpToTheTotal() {
        // Every line is a whole number except the social limit's Essence, which is checked by the totals test.
        for ((name, b) in sheet().breakdowns.filterKeys { it != "Limit Social" }) {
            val sum = b.lines.let { lines ->
                if (name.startsWith("Limit")) lines.last { it.label.startsWith("Sum divided") }.value.toInt() + lines.filter { it.label.startsWith("Bonuses") }.sumOf { it.value.toInt() }
                else lines.sumOf { it.value.toInt() }
            }
            assertEquals(name, b.total, sum)
        }
    }

    @Test
    fun linesNameTheirParts() {
        val lines = sheet().breakdowns["Limit Physical"]!!.lines.map { it.label }
        assertTrue(lines.toString(), lines.containsAll(listOf("Strength x2", "Body", "Reaction")))
    }
}
