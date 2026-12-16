package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.DataEntry
import chummer.core.GameData
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

/** Creation check for vehicles and drones, on small hand-made characters (no Chummer files needed). */
class VehicleChecksTest {
    private val noData = object : GameData {
        override fun get(id: String): DataEntry? = null
        override fun gradeEssence(bioware: Boolean, grade: String): Double? = null
    }

    private fun settings(r5: Boolean, droneMods: Boolean = false, limit: Int = 12) = CharacterSettings(
        "t", "t", mapOf("availability" to limit.toString(), "dronemods" to droneMods.toString()), if (r5) listOf("SR5", "R5") else listOf("SR5"),
        emptyList(), emptyList(), emptyList(), emptyMap(),
    )

    private fun character(vehicles: String): CharacterFile =
        CharacterFile(DocumentBuilderFactory.newInstance().newDocumentBuilder().parse("<character><vehicles>$vehicles</vehicles></character>".byteInputStream()))

    private fun mod(name: String, slots: Int, category: String = "Body", extra: String = "", avail: String = "2") =
        "<mod><name>$name</name><category>$category</category><slots>$slots</slots><rating>0</rating><avail>$avail</avail><included>False</included><equipped>True</equipped>$extra</mod>"

    private fun vehicle(name: String, body: Int, mods: String, category: String = "Cars", avail: String = "4", extra: String = "") =
        "<vehicle><name>$name</name><category>$category</category><body>$body</body><modslots>$body</modslots><avail>$avail</avail><cost>1</cost>$extra<mods>$mods</mods></vehicle>"

    @Test
    fun aVehicleOverTheAvailabilityLimitIsAProblemAndSoIsAnAddedMod() {
        val c = character(vehicle("Fast Car", 8, mod("Big Engine", 1, avail = "14R"), avail = "13F"))
        val p = vehicleProblems(c, settings(r5 = false), noData)
        assertEquals(listOf("Fast Car has availability 13 (limit 12)", "Big Engine (Fast Car) has availability 14 (limit 12)"), p)
        assertEquals(listOf("Big Engine (Fast Car) has availability 14 (limit 13)"), vehicleProblems(c, settings(r5 = false, limit = 13), noData))
        assertTrue(vehicleProblems(c, settings(r5 = false, limit = 20), noData).isEmpty())
    }

    @Test
    fun withoutRigger5SlotsAreBodyButAtLeastFour() {
        val ok = character(vehicle("Bike", 2, mod("A", 2) + mod("B", 2)))
        assertTrue(vehicleProblems(ok, settings(r5 = false), noData).isEmpty())
        val bad = character(vehicle("Bike", 2, mod("A", 3) + mod("B", 2)))
        assertEquals(listOf("More vehicle mod slots used than the vehicle has: Bike"), vehicleProblems(bad, settings(r5 = false), noData))
    }

    @Test
    fun modsThatCameWithTheVehicleUseNoSlots() {
        val included = mod("Free", 9).replace("<included>False", "<included>True")
        assertTrue(vehicleProblems(character(vehicle("Van", 6, included)), settings(r5 = false), noData).isEmpty())
    }

    @Test
    fun withRigger5EachCategoryHasItsOwnSlots() {
        val c = character(vehicle("Car", 6, mod("A", 4, "Powertrain") + mod("B", 4, "Body")))
        assertTrue(vehicleProblems(c, settings(r5 = true), noData).isEmpty())
        val bad = character(vehicle("Car", 6, mod("A", 4, "Powertrain") + mod("B", 3, "Powertrain")))
        assertEquals(1, vehicleProblems(bad, settings(r5 = true), noData).size)
        val extra = character(vehicle("Car", 6, mod("A", 4, "Powertrain") + mod("B", 3, "Powertrain"), extra = "<powertrainmodslots>1</powertrainmodslots>"))
        assertTrue(vehicleProblems(extra, settings(r5 = true), noData).isEmpty())
    }

    @Test
    fun aDroneUnderTheDroneModsRuleGetsOneDowngradeBackAndNoMoreOnTheDroneRule() {
        val downgrade = "<downgrade/>"
        val bodyAndTwoDowngrades = mod("A", 3) + mod("Down1", -1, extra = downgrade) + mod("Down2", -1, extra = downgrade)
        // Slots 2 (+1 for only the first downgrade) = 3; the downgrades themselves are not counted as used.
        val ok = character(vehicle("Drone", 2, bodyAndTwoDowngrades, category = "Drones: Micro"))
        assertTrue(vehicleProblems(ok, settings(r5 = true, droneMods = true), noData).isEmpty())
        val bad = character(vehicle("Drone", 2, mod("A", 4) + mod("Down1", -1, extra = downgrade) + mod("Down2", -1, extra = downgrade), category = "Drones: Micro"))
        assertEquals(1, vehicleProblems(bad, settings(r5 = true, droneMods = true), noData).size)
    }
}
