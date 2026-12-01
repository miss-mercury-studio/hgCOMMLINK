package chummer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The backup zip is built and read here with files the test makes itself, so it needs no Chummer checkout. */
class BackupTest {
    private fun src(kind: Backup.Kind, name: String, text: String) = Backup.Source(kind, name) { ByteArrayInputStream(text.toByteArray()) }

    private fun build(vararg s: Backup.Source, progress: (Int, Int) -> Unit = { _, _ -> }): ByteArray =
        ByteArrayOutputStream().also { Backup.write(it, "app 1.0", s.toList(), progress) }.toByteArray()

    @Test
    fun roundTripKeepsEveryGroupAndContent() {
        val zip = build(
            src(Backup.Kind.CHARACTER, "Viper.chum5", "<character>v</character>"),
            src(Backup.Kind.SETTINGS, "house.xml", "<settings/>"),
            src(Backup.Kind.EARLIER, "Viper-20261101-1200.chum5", "<character>old</character>"),
        )
        val seen = HashMap<String, String>()
        val manifest = Backup.read(ByteArrayInputStream(zip)) { seen[it.kind.name + ":" + it.name] = String(it.bytes) }
        assertEquals("app 1.0", manifest)
        assertEquals("<character>v</character>", seen["CHARACTER:Viper.chum5"])
        assertEquals("<settings/>", seen["SETTINGS:house.xml"])
        assertEquals("<character>old</character>", seen["EARLIER:Viper-20261101-1200.chum5"])
        assertEquals(3, seen.size)
    }

    @Test
    fun inspectCountsWithoutKeepingFiles() {
        val c = Backup.inspect(ByteArrayInputStream(build(
            src(Backup.Kind.CHARACTER, "A.chum5", "<character/>"), src(Backup.Kind.CHARACTER, "B.chum5", "<character/>"),
            src(Backup.Kind.EARLIER, "A-1.chum5", "<character/>"),
        )))
        assertEquals(listOf("A.chum5", "B.chum5"), c.characters)
        assertEquals(1, c.earlier.size)
        assertTrue(c.settings.isEmpty())
        assertFalse(c.isEmpty)
    }

    @Test
    fun duplicateNamesDoNotOverwriteEachOther() {
        val c = Backup.inspect(ByteArrayInputStream(build(
            src(Backup.Kind.CHARACTER, "A.chum5", "1"), src(Backup.Kind.CHARACTER, "A.chum5", "2"),
        )))
        assertEquals(listOf("A.chum5", "A (2).chum5"), c.characters)
    }

    @Test
    fun progressReportsEachFile() {
        val steps = ArrayList<Pair<Int, Int>>()
        build(src(Backup.Kind.CHARACTER, "A.chum5", "1"), src(Backup.Kind.CHARACTER, "B.chum5", "2")) { i, n -> steps += i to n }
        assertEquals(listOf(1 to 2, 2 to 2), steps)
    }

    @Test
    fun aZipWithoutCharactersIsEmpty() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("Data/armor.xml")); it.write("<x/>".toByteArray()); it.closeEntry() }
        val c = Backup.inspect(ByteArrayInputStream(out.toByteArray()))
        assertTrue(c.isEmpty)
        assertNull(c.manifest)
    }

    @Test
    fun handMadeZipsAndPathTricksAreHandled() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            for (n in listOf("My Runner.CHUM5", "../../evil.chum5", "stuff/backups/old.chum5", "readme.txt", ".hidden.chum5")) {
                it.putNextEntry(ZipEntry(n)); it.write("<character/>".toByteArray()); it.closeEntry()
            }
        }
        val c = Backup.inspect(ByteArrayInputStream(out.toByteArray()))
        assertEquals(listOf("My Runner.CHUM5", "evil.chum5"), c.characters)
        assertEquals(listOf("old.chum5"), c.earlier)
    }

    @Test
    fun anOversizedEntryIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("big.chum5"))
            val chunk = ByteArray(1024 * 1024)
            repeat(65) { _ -> it.write(chunk) }
            it.closeEntry()
        }
        try { Backup.inspect(ByteArrayInputStream(out.toByteArray())); fail("expected refusal") } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("too large")) }
    }

    @Test
    fun zipMagicTellsABackupFromACharacter() {
        assertTrue(Backup.looksLikeZip(build(src(Backup.Kind.CHARACTER, "A.chum5", "1"))))
        assertFalse(Backup.looksLikeZip("<?xml version".toByteArray()))
        assertFalse(Backup.looksLikeZip(byteArrayOf(1, 2)))
    }
}
