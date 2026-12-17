package chummer.core.engine

import chummer.core.CharacterIo
import chummer.core.DataPack
import chummer.core.data.CharacterSettings
import chummer.core.data.CustomDataLocator
import chummer.core.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Replays Viper's own expense log against a new, empty character (issue #74). This first slice covers the attribute and
 * active skill improvements: each logged step is bought through [CareerAdvancement] and must cost what Viper's log says.
 * Needs the private reference characters (chummer.reference), so it is left out without them.
 */
class ViperReplayTest {
    private val src = File(System.getProperty("chummer.src"))
    private val ref = File(System.getProperty("chummer.reference"))
    private val campaign = File(ref, "Viper_career")
    private val viper by lazy { CharacterIo.readFile(File(ref, "Viper_career.chum5")) }
    private val settings by lazy {
        CharacterSettings.find(viper.root.text("settings").orEmpty(), File(src, "Chummer/data/settings.xml"), listOf(File(campaign, "settings")))
    }
    private val data by lazy {
        val dirs = CustomDataLocator(listOf(File(src, "Chummer/customdata"), File(campaign, "customdata"))).resolve(settings.customData)
        DataPack.load(File(src, "Chummer/data"), dirs.dirs)
    }

    @Test
    fun attributeAndSkillStepsReplayToTheLoggedPrices() {
        val human = data.byId.entries.first { it.value.file == "metatypes.xml" && it.value.element.tagName == "metatype" && it.value.name == "Human" }.key
        val c = NewCharacter.createKarma(data, settings, NewCharacterRequest(name = "Replay", metatypeId = human))
        val adv = CareerAdvancement(c, data, settings)
        adv.log.manualKarma(100000, "Replay funds")
        val step = Regex("""^(Attribute|Skill) (.+) (\d+) -> (\d+)$""")
        var checked = 0
        for (e in ExpenseLog(viper).entries().filter { it.isKarma }) {
            val (kind, name, from, to) = step.find(e.reason)?.destructured ?: continue
            if (to.toInt() != from.toInt() + 1) continue
            // Bring the new character up to the step's starting rating (those earlier steps were paid at creation or by other means).
            fun current(): Int? = if (kind == "Attribute") adv.attributeOffer(name).from
            else c.skills().firstOrNull { !it.isKnowledge && it.name == name }?.let { it.base + it.karma }
            var guard = 0
            while ((current() ?: break) < from.toInt() && guard++ < 20) {
                if (kind == "Attribute") adv.improveAttribute(name) else adv.improveSkill(c.skills().first { !it.isKnowledge && it.name == name }.guid)
            }
            if (current() != from.toInt()) continue
            val before = adv.log.karma
            val ok = if (kind == "Attribute") adv.improveAttribute(name) else adv.improveSkill(c.skills().first { !it.isKnowledge && it.name == name }.guid)
            if (!ok) continue
            assertEquals(e.reason, e.amount, (adv.log.karma - before).toDouble(), 0.001)
            checked++
        }
        // Viper's log has three attribute steps of this form (AGI, CHA, BOD) and no active skill steps; all three must replay.
        assertTrue("only $checked steps replayed", checked >= 3)
        assertTrue(adv.log.balanced())
    }
}
