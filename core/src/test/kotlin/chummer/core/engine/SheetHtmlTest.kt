package chummer.core.engine

import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The HTML export of a sheet: it holds the sheet's numbers and escapes anything that came from the file. Needs only Chummer's public data. */
class SheetHtmlTest {
    private val src = File(System.getProperty("chummer.src"))
    private val data by lazy { DataPack.load(File(src, "Chummer/data")) }
    private val settings by lazy { CharacterSettings.find("default.xml", File(src, "Chummer/data/settings.xml"), emptyList()) }

    @Test
    fun escapesMarkupAndQuotes() {
        assertEquals("&lt;b&gt;5 &amp; 6&lt;/b&gt; &quot;x&quot; &#39;y&#39;", SheetHtml.escape("<b>5 & 6</b> \"x\" 'y'"))
    }

    @Test
    fun aNewCharacterRendersWithItsNumbersAndNoRawMarkup() {
        val meta = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }
        val c = NewCharacter.createPriority(
            data, settings, NewCharacterRequest(name = "Test <script>alert(1)</script>", alias = "Ace & Co", metatypeId = meta.key),
            PriorityChoice("C", "B", "E", "D", "A", "Mundane", true, talentSkills = emptyList()),
        )
        val sheet = Sheet.build(c, data, settings)
        val html = SheetHtml.render(sheet)
        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("<title>Ace &amp; Co</title>"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("Test &lt;script&gt;"))
        for (a in sheet.attributes) assertTrue("${a.name} missing", html.contains("<td>${a.name}</td><td>${a.total}</td><td>${a.maximum}</td>"))
        assertTrue(html.contains("<td>${sheet.initiativeValue} + ${sheet.initiativeDice}D6</td>"))
        assertTrue(html.trimEnd().endsWith("</html>"))
    }
}
