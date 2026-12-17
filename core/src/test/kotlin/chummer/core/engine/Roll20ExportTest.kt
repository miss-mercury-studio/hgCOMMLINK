package chummer.core.engine

import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Roll20 export: the layout the Roll20 sheets' Chummer importers read, with the numbers the sheet shows. */
class Roll20ExportTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }
    private fun human() = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key

    @Test
    fun attributesAreInTheOrderTheFirstSheetReadsThem() {
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "Test", metatypeId = human()), PriorityChoice("E", "A", "B", "C", "D", "Technomancer", true))
        val sheet = Sheet.build(c, data, settings)
        @Suppress("UNCHECKED_CAST")
        val ch = (Roll20Export.map(c, sheet)["characters"] as Map<String, Any?>)["character"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val block = (ch["attributes"] as List<Any?>).also { assertEquals("0", it[0]) }[1] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val names = (block["attribute"] as List<Map<String, String>>).map { it["name_english"] }
        assertEquals(listOf("BOD", "AGI", "REA", "STR", "CHA", "INT", "LOG", "WIL"), names.take(8))
        assertEquals("Human", ch["metatype"])
        assertEquals(sheet.physicalCM.toString(), ch["physicalcm"])
        assertEquals(sheet.limits.physical.toString(), ch["limitphysical"])
        assertEquals("True", ch["technomancer"])
    }

    @Test
    fun jsonIsEscapedAndNeverChangesTheCharacter() {
        val c = NewCharacter.createPriority(data, settings, NewCharacterRequest(name = "Say \"hi\"\\", metatypeId = human()), PriorityChoice("E", "A", "B", "C", "D", "Technomancer", true))
        val before = c.root.textContent
        val json = Roll20Export.json(c, Sheet.build(c, data, settings))
        assertTrue(json.contains("\"name\": \"Say \\\"hi\\\"\\\\\""))
        assertTrue(json.contains("\"skill\": ["))
        assertEquals(before, c.root.textContent)
    }

    @Test
    fun oneItemIsAnObjectAndSeveralAreAnArray() {
        assertEquals("{\n  \"a\": {\n    \"b\": \"1\"\n  }\n}", Roll20Export.Json.write(mapOf("a" to mapOf("b" to "1"))))
        assertEquals("[\n  \"x\",\n  null\n]", Roll20Export.Json.write(listOf("x", null)))
    }

    private fun munin(): Pair<chummer.core.CharacterFile, Sheet> {
        val f = File(src, "Chummer.Tests/TestFiles/Munin_Career.chum5")
        val c = chummer.core.CharacterIo.readFile(f)
        val st = chummer.core.Fixtures.settings(f, c)
        return c to Sheet.build(c, chummer.core.Fixtures.pack(f, st), st)
    }

    @Suppress("UNCHECKED_CAST")
    private fun careerCharacter(): Map<String, Any?> {
        val (c, sheet) = munin()
        return (Roll20Export.map(c, sheet)["characters"] as Map<String, Any?>)["character"] as Map<String, Any?>
    }

    @Test
    fun aCareerMagicianExportsAttributesSkillsQualitiesSpellsAndMonitors() {
        val (c, sheet) = munin()
        val ch = careerCharacter()
        assertEquals("True", ch["magician"])
        assertEquals(sheet.physicalCM.toString(), ch["physicalcm"])
        assertEquals(sheet.stunCM.toString(), ch["stuncm"])
        assertEquals(sheet.cmOverflow.toString(), ch["cmoverflow"])
        assertTrue(ch["tradition"] != null)
        @Suppress("UNCHECKED_CAST")
        val attrs = ((ch["attributes"] as List<Any?>)[1] as Map<String, Any?>)["attribute"] as List<Map<String, String>>
        assertEquals(sheet.attributes.size, attrs.size)
        for ((a, row) in sheet.attributes.zip(attrs)) { assertEquals(a.name, row["name"]); assertEquals(a.total.toString(), row["total"]) }
        val json = Roll20Export.json(c, sheet)
        for (sp in sheet.magic!!.spells) assertTrue(sp.name, json.contains("\"name\": \"${sp.name}\""))
        assertTrue(json.contains("\"qualities\""))
        for (q in sheet.qualities) assertTrue(q.name, json.contains("\"name\": \"${q.name}\""))
        for (s in sheet.activeSkills.take(5)) assertTrue(s.name, json.contains("\"name\": \"${s.name}\""))
    }

    @Test
    fun gearVehiclesAndWareAreNotExported() {
        val (c, sheet) = munin()
        assertTrue(sheet.sections.gear.isNotEmpty() && sheet.sections.vehicles.isNotEmpty() && sheet.sections.ware.isNotEmpty())
        val ch = careerCharacter()
        for (k in listOf("gears", "gear", "vehicles", "vehicle", "cyberwares", "cyberware", "weapons", "armors", "armor", "contacts")) assertFalse(k, ch.containsKey(k))
        val json = Roll20Export.json(c, sheet)
        for (k in listOf("\"gear\"", "\"gears\"", "\"vehicle\"", "\"vehicles\"", "\"cyberware\"", "\"weapon\"", "\"armor\"", "\"contact\"")) assertFalse(k, json.contains(k))
        for (g in sheet.sections.vehicles) assertFalse(g.name, json.contains("\"${g.name}\""))
    }

    @Test
    fun exportIsDeterministicAndLeavesTheCharacterAlone() {
        val (c, sheet) = munin()
        val before = c.root.textContent
        assertEquals(Roll20Export.json(c, sheet), Roll20Export.json(c, sheet))
        val (c2, sheet2) = munin()
        assertEquals(Roll20Export.json(c, sheet), Roll20Export.json(c2, sheet2))
        assertEquals(before, c.root.textContent)
    }
}
