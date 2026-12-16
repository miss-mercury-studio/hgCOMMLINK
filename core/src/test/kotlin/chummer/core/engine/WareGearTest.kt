package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.DataPack
import chummer.core.child
import chummer.core.children
import chummer.core.data.CharacterSettings
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Gear held in ware: an implanted Cyberdeck takes a cyberdeck, a Commlink a commlink, a Datajack nothing. Needs only Chummer's public data. */
class WareGearTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun id(file: String, tag: String, name: String) = data.byId.entries.first { it.value.file == file && it.value.element.tagName == tag && it.value.name == name }.key
    private fun ware(name: String) = id("cyberware.xml", "cyberware", name)

    private fun character(): CharacterFile =
        NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "T", metatypeId = id("metatypes.xml", "metatype", "Human")), PriorityChoice("C", "B", "E", "D", "A", "Mundane", true))

    private fun held(c: CharacterFile, wareGuid: String) = CyberwareEditor(c, data).findWare(wareGuid)!!.child("gears")?.children("gear").orEmpty()

    @Test
    fun anImplantedCyberdeckTakesOnlyCyberdecks() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val deck = adv.buyWare(ware("Cyberdeck"))
        assertNotNull("the implant can be bought", deck)
        val options = adv.wareGearOptions(deck!!)
        assertTrue("it offers decks", options.isNotEmpty())
        assertEquals(setOf("Cyberdecks"), options.map { it.category }.toSet())
        val link = adv.wareGearOptions(adv.buyWare(ware("Commlink"))!!)
        assertEquals("a commlink implant offers commlinks", setOf("Commlinks"), link.map { it.category }.toSet())
        assertTrue("a datajack holds nothing", adv.wareGearOptions(adv.buyWare(ware("Datajack"))!!).isEmpty())
    }

    @Test
    fun aDeckIsPaidForKeptInTheImplantAndTakenBackWithIt() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val deck = adv.buyWare(ware("Cyberdeck"))!!
        val essence = adv.essenceNow()
        val pick = adv.wareGearOptions(deck).first { it.name == "Erika MCD-1" }
        val spentBefore = NuyenLedger.of(c, settings, data).spent
        val loose = c.root.child("gears")?.children("gear").orEmpty().size

        val gear = adv.buyWareGear(deck, pick.id)
        assertNotNull(gear)
        assertEquals(listOf(pick.name), held(c, deck).map { it.text("name") })
        assertEquals("bought, so not marked as included in the implant", "", held(c, deck).single().text("parentid")?.trim().orEmpty())
        assertEquals("not loose gear", loose, c.root.child("gears")?.children("gear").orEmpty().size)
        assertEquals("no essence", essence, adv.essenceNow(), 1e-9)
        assertEquals("the ledger counts it", spentBefore + pick.cost!!, NuyenLedger.of(c, settings, data).spent, 0.01)

        val line = Sheet.build(c, data, settings).sections.ware.first { it.guid == deck }
        assertTrue(line.takesGear)
        assertEquals(listOf(pick.name), line.gears.map { it.name })
        assertTrue("its Matrix figures show: " + line.gears.single().matrix, line.gears.single().matrix.startsWith("Device ") && "Firewall" in line.gears.single().matrix)

        assertTrue("taken out again in creation", adv.removePurchase(gear!!))
        assertTrue(held(c, deck).isEmpty())
        assertEquals(spentBefore, NuyenLedger.of(c, settings, data).spent, 0.01)
    }

    @Test
    fun aDeckGoesWithTheImplantWhenItIsRemoved() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val before = NuyenLedger.of(c, settings, data).spent
        val deck = adv.buyWare(ware("Cyberdeck"))!!
        val pick = adv.wareGearOptions(deck).filter { it.cost != null && it.cost!! <= NuyenLedger.of(c, settings, data).remaining && it.maxRating == 0 }.minByOrNull { it.cost!! }!!
        val gear = adv.buyWareGear(deck, pick.id)!!
        assertTrue(adv.removePurchase(deck))
        assertNull(CyberwareEditor(c, data).findWare(deck))
        assertNull("the deck went with it", GearEditor(c, data, settings).anywhere(gear))
        assertEquals(before, NuyenLedger.of(c, settings, data).spent, 0.01)
    }

    @Test
    fun gearTheImplantDoesNotTakeIsRefused() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val deck = adv.buyWare(ware("Cyberdeck"))!!
        val other = data.byId.entries.first { it.value.file == "gear.xml" && it.value.element.tagName == "gear" && it.value.category == "Commlinks" }.key
        assertNull(adv.buyWareGear(deck, other))
        assertNull("no such implant", adv.buyWareGear("00000000-0000-0000-0000-000000000000", other))
        assertTrue(held(c, deck).isEmpty())
    }

    @Test
    fun gearUsesTheCapacityOfTheItemItIsFittedIn() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val eyes = adv.buyWare(ware("Cybereyes Basic System"), "Standard", 1)
        assertNotNull(eyes)
        val finder = adv.wareGearOptions(eyes!!).first { it.name == "Single Sensor" }
        assertEquals("rating 1 eyes have 4 capacity", 4.0, adv.wareGearRoom(eyes)!!, 1e-9)
        repeat(4) { assertNotNull("fits ${it + 1}", adv.buyWareGear(eyes, finder.id)) }
        assertEquals(0.0, adv.wareGearRoom(eyes)!!, 1e-9)
        assertEquals("plug-ins and gear share the capacity", 0.0, adv.pluginCapacity()[eyes]!!, 1e-9)
        assertNull("the fifth is over", adv.buyWareGear(eyes, finder.id))
        assertEquals("Not enough capacity left in that item", adv.wareGearBlockReason(eyes, finder.id))
        assertEquals(4, held(c, eyes).size)
        // An implanted deck's [4] is what it takes of the head, so it has no room to count and no limit.
        val deck = adv.buyWare(ware("Cyberdeck"))!!
        assertNull(adv.wareGearRoom(deck))
    }

    @Test
    fun aDeckWhoseFiguresAreSeparateFieldsShowsThemToo() {
        val c = character()
        val adv = CareerAdvancement(c, data, settings)
        val deck = adv.buyWare(ware("Cyberdeck"))!!
        val old = adv.wareGearOptions(deck).first { it.name == "Allegiance Alpha (2050)" }
        assertNotNull(adv.buyWareGear(deck, old.id))
        val line = Sheet.build(c, data, settings).sections.ware.first { it.guid == deck }.gears.single()
        assertEquals("Device 3  Attack 0  Sleaze 0  Data Processing 1  Firewall 1", line.matrix)
    }
}
