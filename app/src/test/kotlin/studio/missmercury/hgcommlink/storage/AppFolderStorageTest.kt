package studio.missmercury.hgcommlink.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Custom data folders under the characters folder: one level deep, only .xml files, only directories. */
class AppFolderStorageTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun touch(f: File) { f.parentFile!!.mkdirs(); f.writeText("<x/>") }

    @Test
    fun listsDirectoriesWithTheirXmlFilesOnly() {
        val root = tmp.newFolder("chars")
        touch(File(root, "Pack/manifest.xml"))
        touch(File(root, "Pack/Weapons.XML"))
        touch(File(root, "Pack/readme.txt"))
        touch(File(root, "Pack/image.png"))
        File(root, "Empty").mkdirs()
        val folders = AppFolderStorage(root).listCustomFolders().associateBy { it.name }
        assertEquals(setOf("Pack", "Empty"), folders.keys)
        assertEquals(setOf("manifest.xml", "Weapons.XML"), folders.getValue("Pack").files.map { it.name }.toSet())
        assertTrue(folders.getValue("Empty").files.isEmpty())
    }

    @Test
    fun ignoresPlainFilesAndDoesNotGoDeeper() {
        val root = tmp.newFolder("chars")
        touch(File(root, "Hero.chum5"))
        touch(File(root, "loose.xml"))
        touch(File(root, "Pack/Nested/manifest.xml"))
        touch(File(root, "Pack/a.xml"))
        val folders = AppFolderStorage(root).listCustomFolders()
        assertEquals(listOf("Pack"), folders.map { it.name })
        assertEquals(listOf("a.xml"), folders.single().files.map { it.name })
    }

    @Test
    fun fileIdsPointAtTheFilesOnDisk() {
        val root = tmp.newFolder("chars")
        touch(File(root, "Pack/a.xml"))
        val f = AppFolderStorage(root).listCustomFolders().single().files.single()
        assertTrue(File(f.id).isFile)
        assertEquals(File(root, "Pack/a.xml").length(), f.size)
    }
}
