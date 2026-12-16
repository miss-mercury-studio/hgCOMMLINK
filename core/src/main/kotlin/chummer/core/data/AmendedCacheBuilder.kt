package chummer.core.data

import chummer.core.DataPack
import java.io.File

/**
 * Builds, at app build time, the amended copies of Chummer's data files for every settings profile Chummer itself ships, so a player who
 * picks one of those profiles does not wait for the slow first amend on the phone. Run by the app's Gradle build; the result ships in the APK.
 *
 * Arguments: Chummer's `data` folder, its `customdata` folder, and the folder to write into.
 */
object AmendedCacheBuilder {
    fun build(dataDir: File, customDataRoot: File, out: File): Int {
        out.deleteRecursively()
        out.mkdirs()
        val locator = CustomDataLocator(listOf(customDataRoot))
        val combos = CharacterSettings.available(File(dataDir, "settings.xml")).map { locator.resolve(it.customData).dirs }
            .filter { it.isNotEmpty() }.distinctBy { it.joinToString("|") { d -> d.guid } }
        // Each combination writes only the files it changes, named by content, so shared files are written once.
        for (dirs in combos) DataPack.load(dataDir, dirs, out, keep = Int.MAX_VALUE)
        return out.listFiles().orEmpty().size
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val n = build(File(args[0]), File(args[1]), File(args[2]))
        println("amended cache: $n file(s) in ${args[2]}")
    }
}
