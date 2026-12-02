package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.DataPack
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The character's free-text notes reach the sheet. Builds a small character from XML; needs only Chummer's public data. */
class SheetNotesTest {
    private val data by lazy { DataPack.load(File(System.getProperty("chummer.src"), "Chummer/data")) }

    private fun sections(xml: String): SheetSections {
        val c = CharacterIo.read("<character>$xml</character>".byteInputStream())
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
}
