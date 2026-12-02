package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.CharacterFile
import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The character's free-text notes reach the sheet, and can be changed. Builds a small character from XML; needs only Chummer's public data. */
class SheetNotesTest {
    private val data by lazy { DataPack.load(File(System.getProperty("chummer.src"), "Chummer/data")) }

    private val settings by lazy { CharacterSettings.find("default.xml", File(System.getProperty("chummer.src"), "Chummer/data/settings.xml"), emptyList()) }

    private fun sections(xml: String) = sections(CharacterIo.read("<character>$xml</character>".byteInputStream()))

    private fun sections(c: CharacterFile): SheetSections {
        return SheetSections.read(c, emptyList(), EssenceEngine(ImprovementSet(Improvement.parseAll(c.root), true), data, true, 2, false), data)
    }

    @Test
    fun theNotesAreReadAndTrimmed() {
        assertEquals("Owes Lucky a favor.\nCheck the Aztechnology file.", sections("<notes>\n  Owes Lucky a favor.\nCheck the Aztechnology file.\n</notes>").notes)
    }

    @Test
    fun aCharacterWithoutNotesHasNoneToShow() {
        assertEquals("", sections("<notes />").notes)
        assertEquals("", sections("").notes)
    }

    private fun edit(c: CharacterFile, text: String) = CareerAdvancement(c, data, settings).setNotes(text)

    @Test
    fun savedNotesAreReadBackAndSurviveSavingTheFile() {
        val c = CharacterIo.read("<character><notes>old</notes></character>".byteInputStream())
        edit(c, "Met Lucky at the docks.\nOwes me one.")
        assertEquals("Met Lucky at the docks.\nOwes me one.", sections(c).notes)
        assertEquals("Met Lucky at the docks.\nOwes me one.", sections(CharacterIo.read(CharacterIo.toBytes(c).inputStream())).notes)
    }

    @Test
    fun notesCanBeAddedToAFileThatHasNoNotesElementAndCleared() {
        val c = CharacterIo.read("<character><name>Test</name></character>".byteInputStream())
        edit(c, "first notes")
        assertEquals("first notes", sections(c).notes)
        edit(c, "")
        assertEquals("", sections(c).notes)
    }

    @Test
    fun markupInNotesIsKeptAsText() {
        val c = CharacterIo.read("<character />".byteInputStream())
        edit(c, "<b>5 & 6</b>")
        assertEquals("<b>5 & 6</b>", sections(CharacterIo.read(CharacterIo.toBytes(c).inputStream())).notes)
    }
}
