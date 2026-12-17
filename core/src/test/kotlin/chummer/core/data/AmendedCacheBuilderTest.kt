package chummer.core.data

import chummer.core.DataPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The amended copies built ahead of time must be found, and give the same data, when the files sit somewhere else (as they do on the phone). */
class AmendedCacheBuilderTest {
    private val src = File(System.getProperty("chummer.src"), "Chummer")

    @Test
    fun shippedCopyIsUsedAndEqualsFreshAmend() {
        val tmp = File(System.getProperty("java.io.tmpdir"), "amended-seed-test-${System.nanoTime()}")
        try {
            val seed = File(tmp, "seed")
            val count = AmendedCacheBuilder.build(File(src, "data"), File(src, "customdata"), seed)
            assertTrue("nothing was built", count > 0)
            // Copy the data and custom data elsewhere, with new modification times, like unpacking them on a device.
            val data = File(tmp, "data").also { File(src, "data").copyRecursively(it) }
            val custom = File(tmp, "customdata").also { File(src, "customdata").copyRecursively(it) }
            data.walkTopDown().forEach { it.setLastModified(System.currentTimeMillis() + 5000) }
            custom.walkTopDown().forEach { it.setLastModified(System.currentTimeMillis() + 5000) }
            val profile = CharacterSettings.available(File(data, "settings.xml")).first { it.customData.isNotEmpty() }
            val dirs = CustomDataLocator(listOf(custom)).resolve(profile.customData).dirs
            assertTrue(dirs.isNotEmpty())
            val lines = ArrayList<String>()
            val cache = File(tmp, "cache")
            val seeded = DataPack.load(data, dirs, cache, lines::add, seedDir = seed)
            assertTrue("no shipped copy used: $lines", lines.any { "shipped with the app" in it })
            assertEquals("nothing should be amended on the spot", 0, cache.listFiles().orEmpty().size)
            val fresh = DataPack.load(data, dirs)
            assertEquals(fresh.byId.size, seeded.byId.size)
            for ((id, e) in fresh.byId) assertEquals(id, e.element.textContent, seeded.byId[id]!!.element.textContent)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
