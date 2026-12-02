package chummer.core.engine

import chummer.core.CharacterIo
import org.junit.Assert.assertEquals
import org.junit.Test

/** The character's free-text notes reach the sheet. Builds a small character from XML, so it needs no Chummer checkout. */
class SheetNotesTest {
    private fun sections(xml: String): SheetSections {
        val c = CharacterIo.read("<character>$xml</character>".byteInputStream())
        return SheetSections.read(c, emptyList(), EssenceEngine(ImprovementSet(Improvement.parseAll(c.root), true), null, true, 2, false), null)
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
