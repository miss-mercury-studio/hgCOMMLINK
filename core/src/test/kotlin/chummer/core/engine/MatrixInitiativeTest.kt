package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.data.CharacterSettings
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull

class MatrixInitiativeTest {
    private val settings = CharacterSettings("s", "s", emptyMap(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
    private val attrs = mapOf(
        "INT" to AttributeResult("INT", 1, 6, 5, 5), "LOG" to AttributeResult("LOG", 1, 6, 4, 4), "RES" to AttributeResult("RES", 1, 6, 6, 6),
    )
    private val none = ImprovementSet(emptyList(), true)

    private fun root(gears: String) = CharacterIo.parse(("<character><gears>$gears</gears></character>").byteInputStream()).documentElement

    private fun commlink(dp: String, active: Boolean, children: String = "") =
        "<gear><name>Test</name><rating>0</rating><canformpersona>Self</canformpersona><devicerating>3</devicerating>" +
            (if (dp.isNotEmpty()) "<dataprocessing>$dp</dataprocessing>" else "") +
            "<active>$active</active><homenode>false</homenode><children>$children</children></gear>"

    @Test
    fun activeCommlinkGivesIntuitionPlusDataProcessing() {
        val r = Matrix.of(root(commlink("4", true)), none, attrs, settings, false, -1)!!
        assertEquals(5 + 4 - 1, r.cold.value)
        assertEquals(3, r.cold.dice)
        assertEquals(4, r.hot.dice)
    }

    @Test
    fun dataProcessingDefaultsToDeviceRatingAndPlugInsAdd() {
        val mod = "<gear><equipped>True</equipped><moddataprocessing>1</moddataprocessing></gear><gear><equipped>False</equipped><moddataprocessing>2</moddataprocessing></gear>"
        val r = Matrix.of(root(commlink("", true, mod)), none, attrs, settings, false, 0)!!
        assertEquals(5 + 3 + 1, r.cold.value)
    }

    @Test
    fun inactiveOrMissingCommlinkGivesNothing() {
        assertNull(Matrix.of(root(commlink("4", false)), none, attrs, settings, false, 0))
        assertNull(Matrix.of(root(""), none, attrs, settings, false, 0))
    }

    @Test
    fun livingPersonaUsesLogicAndAnAiTakesItsHomeNode() {
        val persona = "<gear><name>Living Persona</name><rating>0</rating><canformpersona>Self</canformpersona><devicerating>{RES}</devicerating><dataprocessing>{LOG}</dataprocessing><active>True</active><homenode>True</homenode></gear>"
        val tm = Matrix.of(root(persona), none, attrs, settings, false, 0)!!
        assertEquals(5 + 4, tm.cold.value)
        val ai = Matrix.of(root(persona), none, attrs, settings, true, 0)!!
        assertEquals(5 + 4, ai.hot.value)
        assertEquals(4, ai.hot.dice)
        assertNotNull(ai.commlink)
    }
}
