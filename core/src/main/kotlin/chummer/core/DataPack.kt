package chummer.core

import chummer.core.data.CustomData
import chummer.core.data.CustomDataDir
import org.w3c.dom.Element
import java.io.File

/**
 * Chummer's game data, loaded from the XML files in `data/`, with any custom data folders
 * applied on top in order. Every entry that has an `<id>` child is indexed by that GUID,
 * which is what a character file stores in `<sourceid>`.
 */
class DataPack private constructor(
    val byId: Map<String, DataEntry>,
    val fileCount: Int,
    private val grades: Map<String, Double>,
    /** The names Chummer offers for a license (licenses.xml), for gear that asks which one it is for. */
    val licenses: List<String> = emptyList(),
) : GameData {
    override fun gradeEssence(bioware: Boolean, grade: String): Double? = grades[(if (bioware) "bio:" else "cyb:") + grade]

    override operator fun get(id: String): DataEntry? = byId[id.lowercase()]

    companion object {
        private const val MAX_CACHED_FILES = 60
        private const val ZERO_ID = "00000000-0000-0000-0000-000000000000"

        /**
         * Load the base data and apply [customDirs] (already in load order).
         *
         * Applying custom data is slow on a phone (XPath over large documents), so when [cacheDir] is given the
         * amended document of each changed data file is saved there and read back next time. A cached file is
         * named after a fingerprint of the base file and every custom file that affects it, so editing either
         * simply produces a new cache entry; the oldest entries are deleted beyond a fixed number.
         *
         * [log] is told what is happening, one short line at a time (each data file, custom data applied to it, how many entries it gave), so a
         * screen can show real progress while the data loads.
         */
        fun load(dataDir: File, customDirs: List<CustomDataDir> = emptyList(), cacheDir: File? = null, log: (String) -> Unit = {}, seedDir: File? = null, keep: Int = MAX_CACHED_FILES): DataPack {
            cacheDir?.mkdirs()
            val used = HashSet<String>()
            val index = HashMap<String, DataEntry>(20_000)
            val grades = HashMap<String, Double>()
            val licenses = ArrayList<String>()
            val files = dataDir.listFiles { f -> f.extension == "xml" }.orEmpty().sortedBy { it.name }
            log("found ${files.size} data files" + if (customDirs.isEmpty()) "" else ", ${customDirs.size} custom data folder(s): " + customDirs.joinToString(", ") { it.name })
            for (f in files) {
                val before = index.size
                val doc = try {
                    amendedDocument(f, customDirs, cacheDir, seedDir, used, log)
                } catch (e: Exception) {
                    log("skipped ${f.name}: unreadable")
                    continue
                }
                val stack = ArrayDeque<Element>().apply { add(doc.documentElement) }
                while (stack.isNotEmpty()) {
                    val e = stack.removeLast()
                    val kids = e.children()
                    if (e.tagName == "grade" && (f.name == "cyberware.xml" || f.name == "bioware.xml")) {
                        val gn = kids.firstOrNull { it.tagName == "name" }?.textContent?.trim()
                        val ge = kids.firstOrNull { it.tagName == "ess" }?.textContent?.trim()?.toDoubleOrNull()
                        if (gn != null && ge != null) grades[(if (f.name == "bioware.xml") "bio:" else "cyb:") + gn] = ge
                    }
                    val id = kids.firstOrNull { it.tagName == "id" }?.textContent?.trim()
                    // The all-zero GUID means "no entry" in character files; some data rows use it as a placeholder.
                    if (!id.isNullOrEmpty() && id != ZERO_ID && kids.any { it.tagName == "name" }) {
                        index.putIfAbsent(id.lowercase(), DataEntry(f.name, e))
                    }
                    if (f.name == "licenses.xml" && e.tagName == "license" && kids.isEmpty()) e.textContent.trim().takeIf { it.isNotEmpty() }?.let { licenses += it }
                    stack.addAll(kids)
                }
                log("${f.name}: ${index.size - before} entries")
            }
            // Keep the cache bounded: different characters may use different custom data, so drop only the oldest entries.
            cacheDir?.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(keep).forEach { it.delete() }
            return DataPack(index, files.size, grades, licenses.distinct().sortedBy { it.lowercase() })
        }

        private fun amendedDocument(base: File, customDirs: List<CustomDataDir>, cacheDir: File?, seedDir: File?, used: MutableSet<String>, log: (String) -> Unit): org.w3c.dom.Document {
            val custom = if (customDirs.isEmpty()) emptyList() else CustomData.filesFor(base.name, customDirs)
            if (custom.isEmpty()) return parseXml(base)
            val cacheName = if (cacheDir != null) base.name + "." + fingerprint(base, custom) + ".xml" else null
            val cached = cacheName?.let { File(cacheDir, it) }
            // A copy built ahead of time (shipped with the app) for the profiles Chummer itself offers; read-only, never trimmed.
            val seeded = cacheName?.let { File(seedDir ?: return@let null, it) }?.takeIf { it.isFile }
            if (seeded != null && cached?.isFile != true) {
                runCatching { return parseXml(seeded).also { log("${base.name}: amended copy shipped with the app (${custom.size} custom file(s))") } }
            }
            if (cached != null) {
                used += cached.name
                if (cached.isFile) runCatching { return parseXml(cached).also { cached.setLastModified(System.currentTimeMillis()); log("${base.name}: amended copy from cache (${custom.size} custom file(s))") } }
            }
            val doc = parseXml(base)
            log("applying ${custom.size} custom file(s) to ${base.name}: " + custom.joinToString(", ") { it.name })
            CustomData.apply(doc, base.name, customDirs)
            if (cached != null) runCatching { writeXml(doc, cached) }
            return doc
        }

        private fun fingerprint(base: File, custom: List<File>): String {
            // From what the files contain, not where they are or when they were copied, so a copy built on another machine matches.
            val sha = java.security.MessageDigest.getInstance("SHA-1")
            for (f in listOf(base) + custom) {
                sha.update("${f.parentFile?.name}/${f.name}:${f.length()}|".toByteArray())
                sha.update(f.readBytes().filter { it != 13.toByte() }.toByteArray())
            }
            return sha.digest().take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
