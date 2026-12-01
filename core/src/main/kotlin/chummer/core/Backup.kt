package chummer.core

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a backup zip holds: characters, the settings files beside them, and the app's private earlier copies. */
object Backup {
    const val CHARACTERS = "characters/"
    const val SETTINGS = "settings/"
    const val EARLIER = "backups/"
    const val MANIFEST = "manifest.txt"

    /** The most one entry may unpack to. A character with a mugshot is about 2 MB; this stops a zip bomb. */
    const val MAX_ENTRY_BYTES = 64L * 1024 * 1024

    enum class Kind { CHARACTER, SETTINGS, EARLIER }

    /** A file to put in the zip. The stream is opened when it is written and closed after, so nothing is held in memory. */
    class Source(val kind: Kind, val name: String, val open: () -> InputStream)

    /** Whether the first bytes are a zip's ("PK"), used to tell a backup from a single character that arrives by "open with". */
    fun looksLikeZip(head: ByteArray, length: Int = head.size) =
        length >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()

    /** Write [sources] to [out] as a backup zip with a manifest first. [onProgress] gets (files written, total). */
    fun write(out: OutputStream, manifest: String, sources: List<Source>, onProgress: (Int, Int) -> Unit = { _, _ -> }) {
        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(manifest.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        val used = HashSet<String>()
        sources.forEachIndexed { i, s ->
            val entry = unique(used, folder(s.kind) + zipSafe(s.name))
            zip.putNextEntry(ZipEntry(entry))
            s.open().use { it.copyTo(zip) }
            zip.closeEntry()
            onProgress(i + 1, sources.size)
        }
        zip.finish()
        zip.flush()
    }

    private fun folder(kind: Kind) = when (kind) {
        Kind.CHARACTER -> CHARACTERS
        Kind.SETTINGS -> SETTINGS
        Kind.EARLIER -> EARLIER
    }

    private fun zipSafe(name: String) = name.substringAfterLast('/').substringAfterLast('\\').ifBlank { "file" }

    private fun unique(used: MutableSet<String>, wanted: String): String {
        var candidate = wanted
        var n = 2
        val dot = wanted.lastIndexOf('.').takeIf { it > wanted.lastIndexOf('/') } ?: wanted.length
        while (!used.add(candidate)) candidate = wanted.substring(0, dot) + " (" + n++ + ")" + wanted.substring(dot)
        return candidate
    }

    /** One file read from a backup zip. */
    class Item(val kind: Kind, val name: String, val bytes: ByteArray)

    /** Counts and names of what a zip holds, shown before anything is written. */
    class Contents(val characters: List<String>, val settings: List<String>, val earlier: List<String>, val manifest: String?) {
        val isEmpty get() = characters.isEmpty()
    }

    /** Which group a zip entry belongs to, or null for a file the app does not restore. Folders are told apart by name, so a zip put together by hand also works. */
    fun classify(entryName: String): Kind? {
        val path = entryName.replace('\\', '/')
        val file = path.substringAfterLast('/')
        if (file.isEmpty() || file.startsWith(".")) return null
        val lower = file.lowercase()
        return when {
            lower.endsWith(".chum5") -> if (path.split('/').dropLast(1).any { it.equals("backups", true) }) Kind.EARLIER else Kind.CHARACTER
            lower.endsWith(".xml") -> Kind.SETTINGS
            else -> null
        }
    }

    /** Read every restorable file in the zip one at a time; [visit] sees each and nothing else is kept. */
    fun read(input: InputStream, visit: (Item) -> Unit): String? {
        val zip = ZipInputStream(input)
        var manifest: String? = null
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            val isManifest = entry.name.substringAfterLast('/').equals(MANIFEST, true)
            val kind = classify(entry.name)
            if (kind == null && !isManifest) continue
            val bytes = readLimited(zip, entry.name)
            if (isManifest) manifest = String(bytes, Charsets.UTF_8) else visit(Item(kind!!, zipSafe(entry.name), bytes))
        }
        return manifest
    }

    private fun readLimited(zip: ZipInputStream, name: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= MAX_ENTRY_BYTES) { "$name is too large to be a character" }
        }
        return out.toByteArray()
    }

    /** List what the zip holds without keeping any of it. */
    fun inspect(input: InputStream): Contents {
        val characters = ArrayList<String>()
        val settings = ArrayList<String>()
        val earlier = ArrayList<String>()
        val manifest = read(input) {
            when (it.kind) {
                Kind.CHARACTER -> characters += it.name
                Kind.SETTINGS -> settings += it.name
                Kind.EARLIER -> earlier += it.name
            }
        }
        return Contents(characters, settings, earlier, manifest)
    }

    /** The message for a zip with no character in it. */
    const val NOTHING_TO_RESTORE =
        "This zip has no characters in it. A backup holds .chum5 files, in a characters folder."
}
