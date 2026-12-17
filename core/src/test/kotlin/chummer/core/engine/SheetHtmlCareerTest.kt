package chummer.core.engine

import chummer.core.CharacterFile
import chummer.core.CharacterIo
import chummer.core.Fixtures
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The HTML export of real career characters: Munin (a magician with gear, ware, a vehicle) and Viper (street sam). */
class SheetHtmlCareerTest {
    private val src = File(System.getProperty("chummer.src"))
    private val ref = File(System.getProperty("chummer.reference"))

    private fun build(f: File): Pair<CharacterFile, Sheet> {
        val c = CharacterIo.readFile(f)
        val settings = Fixtures.settings(f, c)
        return c to Sheet.build(c, Fixtures.pack(f, settings), settings)
    }
    private val munin by lazy { build(File(src, "Chummer.Tests/TestFiles/Munin_Career.chum5")) }
    private val viper by lazy { build(File(ref, "Viper_career.chum5")) }

    private fun count(s: String, sub: String) = Regex(Regex.escape(sub)).findAll(s).count()
    private fun e(v: Any?) = SheetHtml.escape(v.toString())

    @Test
    fun magicianShowsMagicGearAndWare() {
        val sheet = munin.second
        val html = SheetHtml.render(sheet)
        assertTrue(sheet.magic != null && sheet.magic!!.spells.isNotEmpty())
        assertTrue(html.contains("<h2>Magic</h2>"))
        assertTrue(html.contains("Tradition: ${e(sheet.magic!!.tradition)}"))
        for (sp in sheet.magic!!.spells) assertTrue(sp.name, html.contains("<td>${e(sp.name)}</td>"))
        for (a in sheet.attributes) assertTrue(a.name, html.contains("<td>${a.name}</td><td>${a.total}</td><td>${a.maximum}</td>"))
        assertTrue(html.contains("Career"))
        assertTrue(html.contains("<h2>Cyberware and bioware</h2>"))
        for (w in sheet.sections.ware) assertTrue(w.name, html.contains(e(w.name)))
        assertTrue(sheet.sections.gear.isNotEmpty())
        for (g in sheet.sections.gear) assertTrue(g.name, html.contains(e(g.name)))
        for (v in sheet.sections.vehicles) assertTrue(v.name, html.contains(e(v.name)))
        assertTrue(html.contains("Essence ${"%.2f".format(java.util.Locale.ROOT, sheet.essence)}"))
        for (q in sheet.qualities) assertTrue(q.name, html.contains(e(q.name)))
    }

    @Test
    fun viperShowsWeaponsWareAndContacts() {
        val sheet = viper.second
        val html = SheetHtml.render(sheet)
        assertTrue(html.contains("<td>Ruger Super Warhawk</td><td>13P</td>"))
        assertEquals(9, sheet.sections.ware.size)
        for (w in sheet.sections.ware) assertTrue(w.name, html.contains(e(w.name)))
        for (c in sheet.sections.contacts) assertTrue(c.name, html.contains(e(c.name)))
        assertTrue(html.contains("<h2>Gear</h2>"))
    }

    @Test
    fun noRawMarkupLeaksAndTagsBalance() {
        for ((_, sheet) in listOf(munin, viper)) {
            val html = SheetHtml.render(sheet)
            // Everything the page writes is inside our own tags: no unescaped angle bracket from data, no nested script.
            assertFalse(html.contains("<script"))
            assertFalse(html.contains("&amp;amp;") && !sheet.name.contains("&amp;"))
            for (tag in listOf("table", "tr", "p", "h2", "footer", "body", "html", "head", "style", "title", "h1")) {
                assertEquals("<$tag> balance", count(html, "<$tag>") + count(html, "<$tag "), count(html, "</$tag>"))
            }
            assertEquals(count(html, "<td>"), count(html, "</td>"))
            assertEquals(count(html, "<th>"), count(html, "</th>"))
            assertEquals(1, count(html, "<body>"))
            assertTrue(html.trimEnd().endsWith("</body></html>"))
            // No Kotlin object dump or null leaked into the page.
            assertFalse(html.contains("null"))
            assertFalse(html.contains("Line(") || html.contains("Sheet("))
        }
    }

    @Test
    fun hostileNamesAreEscapedEverywhere() {
        val hostile = "<script>alert(\"x\")</script>"
        val s = munin.second
        val sheet = s.copy(
            name = hostile, alias = "A<img src=x onerror=1>",
            qualities = s.qualities.map { it.copy(name = hostile, extra = "<b>") },
            sections = s.sections.copy(
                gear = s.sections.gear.map { it.copy(name = hostile, extra = hostile) },
                contacts = s.sections.contacts.map { it.copy(name = hostile) },
                notes = hostile,
            ),
        )
        val html = SheetHtml.render(sheet)
        assertFalse(html.contains("<script"))
        assertFalse(html.contains("<img"))
        assertFalse(html.contains("<b>"))
        assertTrue(html.contains("&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;"))
        assertTrue(html.contains("<title>A&lt;img src=x onerror=1&gt;</title>"))
    }

    @Test
    fun renderingIsDeterministic() {
        assertEquals(SheetHtml.render(munin.second), SheetHtml.render(munin.second))
    }
}
