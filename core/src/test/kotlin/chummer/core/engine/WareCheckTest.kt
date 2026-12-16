package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.child
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chummer's creation checks for ware capacity and banned grades, on hand-written ware. */
class WareCheckTest {
    private fun ware(vararg items: String) =
        CharacterIo.parse("<character><cyberwares>${items.joinToString("")}</cyberwares></character>".byteInputStream()).documentElement.child("cyberwares")

    private fun item(name: String, capacity: String, rating: Int = 0, grade: String = "Standard", children: String = "", gears: String = "") =
        "<cyberware><guid>g-$name</guid><name>$name</name><capacity>$capacity</capacity><rating>$rating</rating><grade>$grade</grade>" +
            "<children>$children</children><gears>$gears</gears></cyberware>"

    @Test
    fun partsWithinCapacityPass() {
        val eyes = item("Cybereyes", "12", children = item("Flare compensation", "[1]") + item("Camera", "[4]"))
        assertEquals(emptyList<String>(), WareCheck.problems(ware(eyes), true, emptyList()))
    }

    @Test
    fun partsOverCapacityAreNamed() {
        val eyes = item("Cybereyes", "12", children = item("Camera", "[8]") + item("Smartlink", "[6]"))
        val problems = WareCheck.problems(ware(eyes), true, emptyList())
        assertEquals(1, problems.size)
        assertTrue(problems[0], problems[0].startsWith("The following 1 items are over their Capacity:"))
        assertTrue(problems[0].contains("- Cybereyes"))
    }

    @Test
    fun capacityIsOnlyEnforcedWhenTheSettingsSayWhen() {
        val eyes = item("Cybereyes", "4", children = item("Camera", "[8]"))
        assertEquals(emptyList<String>(), WareCheck.problems(ware(eyes), false, emptyList()))
    }

    @Test
    fun ratingAndSlashFormsCount() {
        // Capacity worked from the rating, plug-ins using the part after the slash, gear fitted inside using its own brackets.
        val limb = item("Cyberlimb", "Rating*2/[1]", rating = 2, children = item("Mod", "5/[3]") + item("Other", "[*]"), gears = "<gear><capacity>[1]</capacity></gear>")
        assertEquals(0.0, WareCheck.remaining(limb.let { ware(it)!!.firstChild as org.w3c.dom.Element })!!, 1e-9)
        val over = item("Cyberlimb", "Rating*2/[1]", rating = 2, children = item("Mod", "5/[5]"))
        assertEquals(1, WareCheck.problems(ware(over), true, emptyList()).size)
    }

    @Test
    fun builtInPartsAndBracketOnlyItemsAreFree() {
        val child = "<cyberware><guid>c</guid><name>Built in</name><capacity>[9]</capacity><parentid>g-Host</parentid><grade>Standard</grade></cyberware>"
        assertEquals(emptyList<String>(), WareCheck.problems(ware(item("Host", "2", children = child)), true, emptyList()))
        // An item whose capacity is only what it takes of its parent has none of its own to run out of.
        assertEquals(emptyList<String>(), WareCheck.problems(ware(item("Plug", "[2]", children = item("X", "[5]"))), true, emptyList()))
    }

    @Test
    fun bannedGradesAreNamedIncludingVariants() {
        val used = item("Muscle replacement", "", grade = "Used")
        val adapsin = item("Datajack", "", grade = "Used (Adapsin)")
        val fine = item("Smartlink", "", grade = "Alphaware")
        val problems = WareCheck.problems(ware(used, adapsin, fine), false, listOf("Used"))
        assertEquals(1, problems.size)
        assertTrue(problems[0].startsWith(WareCheck.GRADE_MESSAGE))
        assertTrue(problems[0].contains("Muscle replacement") && problems[0].contains("Datajack") && !problems[0].contains("Smartlink"))
        assertEquals(emptyList<String>(), WareCheck.problems(ware(used), false, emptyList()))
    }
}
