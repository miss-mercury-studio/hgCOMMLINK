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
}
