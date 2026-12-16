package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.CharacterIo
import chummer.core.DataPack
import chummer.core.child
import chummer.core.data.CharacterSettings
import chummer.core.data.CustomDataLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File

/** The Restricted Gear quality: slots, one per item over the availability limit, and how a host's children count. */
class RestrictedGearTest {
    private val src = File(System.getProperty("chummer.src"))
    private val ref = File(System.getProperty("chummer.reference"))
    private val settings by lazy { CharacterSettings.find("ab2a5404-252f-4100-9efa-7ac281c5cb9b", File(src, "Chummer/data/settings.xml"), listOf(ref)) }
    private val data by lazy {
        val resolved = CustomDataLocator(listOf(File(src, "Chummer/customdata"))).resolve(settings.customData)
        DataPack.load(File(src, "Chummer/data"), resolved.dirs)
    }
    private val limit get() = settings.int("availability", 12)
    private fun fresh() = CharacterIo.readFile(File(ref, "New_Empty.chum5")).also { c -> val e = CharacterEditor(c, data, settings = settings); repeat(10) { e.changeNuyenBp(1) } }
    private fun quality(c: CharacterFile) = CharacterEditor(c, data, settings = settings).addQuality(data.byId.entries.first { it.value.file == "qualities.xml" && it.value.name == "Restricted Gear" }.key)

    /** Cheap gear between the limit and the quality's cap of 24. */
    private val scarce by lazy {
        data.byId.entries.filter { (_, e) ->
            e.file == "gear.xml" && e.element.tagName == "gear" && e.element.child("minrating") == null &&
                (Availability.parse(e.element.child("avail")?.textContent.orEmpty(), 1)?.number ?: 0) in (limit + 1)..24 &&
                !e.element.child("avail")?.textContent.orEmpty().trim().startsWith("+") && e.element.child("gears") == null &&
                (GearEditor.unitCost(e.element, 1) ?: 1e12) < 2000.0
        }.map { it.key }
    }

    @Test
    fun oneSlotCoversOneOverLimitItem() {
        val c = fresh()
        val adv = CareerAdvancement(c, data, settings)
        assertTrue("need two items over the limit", scarce.size >= 2)
        val (a, b) = scarce
        // Without the quality nothing over the limit can be bought, and the note says so.
        assertNull(adv.buyGear(a))
        assertEquals(false, adv.availabilityNote(a)?.second)
        quality(c)
        assertEquals(true, adv.availabilityNote(a)?.second)
        val guid = adv.buyGear(a)
        assertNotNull(guid)
        assertEquals(emptyList<String>(), availabilityProblems(c, settings, data))
        // The one slot is used: another over-limit item, or a second piece of the same one, is refused.
        assertNull(adv.buyGear(b))
        assertEquals(false, adv.availabilityNote(a)?.second)
        // Taking the first out frees the slot.
        assertTrue(adv.removePurchase(guid!!))
        assertNotNull(adv.buyGear(b))
    }

    @Test
    fun gearUsesOneSlotPerPiece() {
        val c = fresh()
        val adv = CareerAdvancement(c, data, settings)
        quality(c); quality(c)
        val a = scarce.first()
        assertNull("three pieces need three slots", adv.buyGear(a, qty = 3.0))
        assertNotNull(adv.buyGear(a, qty = 2.0))
        assertEquals(emptyList<String>(), availabilityProblems(c, settings, data))
        assertNull(adv.buyGear(a))
    }

    // ---- hosts and children, built by hand in the character file

    private fun gear(c: CharacterFile, name: String, avail: String, qty: Int = 1, parent: Element? = null): Element {
        val doc = c.root.ownerDocument
        fun el(tag: String, text: String? = null) = doc.createElement(tag).also { if (text != null) it.textContent = text }
        val g = el("gear")
        g.appendChild(el("name", name)); g.appendChild(el("avail", avail)); g.appendChild(el("qty", qty.toString())); g.appendChild(el("children"))
        val list = if (parent == null) c.root.child("gears") ?: error("no gears") else parent.child("children")!!
        list.appendChild(g)
        return g
    }

    @Test
    fun plusChildrenRaiseTheHostAndUseNoSlotOfTheirOwn() {
        val c = fresh()
        quality(c)
        val host = gear(c, "Host", "10")
        gear(c, "Mod", "+4", parent = host)
        // 10 + 4 = 14 is over 12 and under 24: the host takes the slot, the "+" child takes none.
        val r = RestrictedGear.check(c, settings, data)
        assertEquals(emptyList<String>(), r.over)
        assertEquals(listOf("Host"), r.used)
        // A "+" child that pushes the host past the cap leaves the host uncovered.
        gear(c, "Big mod", "+12", parent = host)
        assertEquals(listOf("Host has availability 26 (limit $limit)"), RestrictedGear.check(c, settings, data).over)
    }

    @Test
    fun aRestrictedHostCanHaveRestrictedChildrenWhichNeedTheirOwnSlots() {
        val c = fresh()
        quality(c)
        val host = gear(c, "Host", "16")
        gear(c, "Part", "14", parent = host)
        // The host uses the only slot; the part, with a plain availability, is an item of its own and is over.
        assertEquals(listOf("Part has availability 14 (limit $limit)"), RestrictedGear.check(c, settings, data).over)
        quality(c)
        val r = RestrictedGear.check(c, settings, data)
        assertEquals(emptyList<String>(), r.over)
        assertEquals(listOf("Host", "Part"), r.used)
        assertTrue(r.remaining.isEmpty())
        assertFalse(RestrictedGear.canTake(c, settings, data, 13))
    }

    @Test
    fun partsIncludedWithTheirHostCountForNothing() {
        val c = fresh()
        val host = gear(c, "Host", "8")
        val part = gear(c, "Part", "20", parent = host)
        part.appendChild(c.root.ownerDocument.createElement("includedinparent").also { it.textContent = "True" })
        assertEquals(emptyList<String>(), RestrictedGear.check(c, settings, data).over)
    }
}
