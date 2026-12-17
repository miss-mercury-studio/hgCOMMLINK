package studio.missmercury.hgcommlink

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.FileProvider
import chummer.core.Backup
import chummer.core.CharacterFile
import chummer.core.CharacterIo
import studio.missmercury.hgcommlink.storage.AppFolderStorage
import studio.missmercury.hgcommlink.storage.CharacterStorage
import studio.missmercury.hgcommlink.storage.StoredFile
import studio.missmercury.hgcommlink.storage.TreeStorage
import java.io.File

/** The shorter side, in pixels, a list portrait is kept at or above while it is shrunk (the list draws it at 64 dp). */
private const val THUMBNAIL_PX = 96

/** A stored file plus the summary read from it (or the reason it could not be read), and a small copy of the portrait if it has one. */
data class CharacterEntry(val file: StoredFile, val summary: CharacterFile.Summary?, val error: String?, val thumbnail: ImageBitmap? = null)

/** Saving was refused because the character's file is no longer there: it was deleted or moved from outside the app. */
class FileMissingException : Exception("The file is no longer there")

/** What a move into a chosen folder did: files moved, and files left where they were (with why). */
data class MoveResult(val moved: Int, val problems: List<String>)

/** What a restore did. */
data class RestoreResult(val characters: Int, val skippedSame: Int, val settings: Int, val problems: List<String>)

/** Owns the current storage location and the import, export and delete operations. */
class CharacterRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("storage", Context.MODE_PRIVATE)
    private val summaryCache = HashMap<String, Pair<Pair<Long, Long>, CharacterEntry>>()

    @Volatile
    var storage: CharacterStorage = restore()
        private set

    private fun appFolder() = AppFolderStorage(File(context.filesDir, "characters"))

    private fun restore(): CharacterStorage {
        val uri = prefs.getString("tree", null)?.let(Uri::parse) ?: return appFolder()
        val granted = context.contentResolver.persistedUriPermissions
            .any { it.uri == uri && it.isReadPermission && it.isWritePermission }
        return if (granted) TreeStorage(context, uri) else appFolder()
    }

    /**
     * True once, when a shared folder was chosen but its permission is gone (a restore onto a new phone does not bring the permission
     * back), so the app has fallen back to app storage. It is remembered per folder, so the message is not repeated.
     */
    fun takeLostFolderNotice(): Boolean {
        val tree = prefs.getString("tree", null) ?: return false
        if (prefs.getString("lost_folder_told", null) == tree) return false
        val uri = Uri.parse(tree)
        val granted = context.contentResolver.persistedUriPermissions
            .any { it.uri == uri && it.isReadPermission && it.isWritePermission }
        if (granted) return false
        prefs.edit().putString("lost_folder_told", tree).apply()
        return true
    }

    /**
     * Whether a new player should be asked to choose a folder: no choice has been made, no folder is stored, and app storage
     * holds no characters (someone who already has characters keeps them and gets the app-storage warning instead).
     */
    fun needsWelcome(): Boolean =
        !prefs.getBoolean("welcomed", false) && prefs.getString("tree", null) == null && appFolder().list().isEmpty()

    /** The welcome has been answered; it is never shown again. */
    fun markWelcomed() {
        prefs.edit().putBoolean("welcomed", true).apply()
    }

    /** Switch to a folder chosen in the system picker, keeping access across restarts. */
    fun useFolder(tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().putString("tree", tree.toString()).putBoolean("welcomed", true).apply()
        summaryCache.clear()
        storage = TreeStorage(context, tree)
    }

    /** How many characters and settings files app storage holds now (what a move into a folder would carry over). */
    fun appStorageCount(): Int = appFolder().let { it.list().size + it.listSettingsFiles().size }

    /**
     * Copy everything in app storage into the current storage, check each copy reads back the same, then delete the
     * app-storage original. A file that fails is left in app storage and reported.
     */
    @Synchronized
    fun moveAppStorageToCurrent(): MoveResult {
        val from = appFolder()
        val to = storage
        if (to is AppFolderStorage) return MoveResult(0, emptyList())
        var moved = 0
        val problems = ArrayList<String>()
        fun move(f: StoredFile, create: (String) -> Pair<String, java.io.OutputStream>) {
            var newId: String? = null
            try {
                val (id, out) = create(f.name)
                newId = id
                out.use { o -> from.open(f.id).use { it.copyTo(o) } }
                check(sameContent({ from.open(f.id) }, { to.open(id) })) { "the copy did not read back the same" }
                from.delete(f.id)
                moved++
            } catch (e: Exception) {
                newId?.let { runCatching { to.delete(it) } }
                problems += "${f.name}: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        from.list().forEach { move(it, to::create) }
        from.listSettingsFiles().forEach { move(it, to::createSettings) }
        summaryCache.clear()
        return MoveResult(moved, problems)
    }

    /** Characters are a few MB at most, so both are read whole to compare. */
    private fun sameContent(a: () -> java.io.InputStream, b: () -> java.io.InputStream): Boolean =
        a().use { it.readBytes() }.contentEquals(b().use { it.readBytes() })

    fun useAppFolder() {
        prefs.edit().remove("tree").apply()
        summaryCache.clear()
        storage = appFolder()
    }

    @Synchronized
    fun list(): List<CharacterEntry> {
        val log = LoadLog.storage
        log.reset()
        log.add("scanning ${storage.label}")
        val files = storage.list().sortedBy { it.name.lowercase() }
        log.add("found ${files.size} character file(s)")
        return files.map { f ->
            val key = f.modified to f.size
            summaryCache[f.id]?.takeIf { it.first == key }?.second?.also { log.add("${f.name}: unchanged") }
                ?: run { log.add("reading ${f.name}"); read(f).also { summaryCache[f.id] = key to it } }
        }.also { log.add("roster ready") }
    }

    private fun read(f: StoredFile): CharacterEntry = try {
        val character = storage.open(f.id).use { CharacterIo.read(it) }
        CharacterEntry(f, character.summary(), null, character.mainMugshot()?.let { decodePortrait(it, THUMBNAIL_PX) })
    } catch (e: Exception) {
        CharacterEntry(f, null, e.message ?: e.javaClass.simpleName)
    }

    /**
     * Copy the `.xml` files kept beside the characters into the app's folders (replacing what was there).
     * Files that belong to a custom data folder (a manifest, `amend_`, `custom_` and `override_` files) go to
     * [customDir]; the rest (settings profiles) go to [settingsDir]. Subfolders of the characters folder are
     * copied to [customDir] as folders of their own (found by the GUID in their manifest). Returns how many files were copied.
     */
    @Synchronized
    fun syncSideFiles(settingsDir: File, customDir: File): Int {
        val shared = File(customDir, "Shared folder")
        settingsDir.mkdirs()
        shared.mkdirs()
        val wanted = HashMap<File, StoredFile>()
        for (f in storage.listSettingsFiles()) {
            val lower = f.name.lowercase()
            val isCustom = lower == "manifest.xml" || listOf("amend_", "custom_", "override_").any { lower.startsWith(it) }
            wanted[File(if (isCustom) shared else settingsDir, f.name)] = f
        }
        // Each subfolder keeps its own name (Chummer's profiles may list a folder by name).
        val folderDirs = HashSet<File>()
        for (folder in storage.listCustomFolders()) {
            if (folder.name.isBlank() || folder.name == "." || folder.name == ".." || folder.name.any { it == '/' || it == '\\' }) continue
            val dir = File(customDir, if (folder.name == shared.name) folder.name + " (folder)" else folder.name)
            dir.mkdirs()
            folderDirs += dir
            for (f in folder.files) wanted[File(dir, f.name)] = f
        }
        // Remove copies whose source is gone, and folders that are no longer there.
        for (dir in listOf(settingsDir, shared) + folderDirs) dir.listFiles().orEmpty().filter { it.isFile && it !in wanted }.forEach { it.delete() }
        customDir.listFiles().orEmpty().filter { it.isDirectory && it != shared && it !in folderDirs }.forEach { it.deleteRecursively() }
        var n = 0
        for ((target, source) in wanted) {
            // Unchanged files are left alone, so the loaded game data stays valid between opens.
            if (target.isFile && target.length() == source.size && target.lastModified() == source.modified) { n++; continue }
            try {
                storage.open(source.id).use { i -> target.outputStream().use { i.copyTo(it) } }
                if (source.modified > 0) target.setLastModified(source.modified)
                n++
            } catch (e: Exception) {
                // An unreadable file is skipped; the sheet then warns about what is missing.
            }
        }
        return n
    }

    /** Save a newly created character as a new file. */
    @Synchronized
    fun saveNew(character: CharacterFile, displayName: String): StoredFile {
        val (id, out) = storage.create(displayName)
        out.use { CharacterIo.write(character, it) }
        summaryCache.clear()
        return storage.list().first { it.id == id }
    }

    private val backedUp = HashSet<String>()

    /**
     * Write an edited character back to its file. The first save of each file in a session keeps the original
     * as a timestamped copy in the app's private backups folder, so a bad edit can be recovered.
     */
    @Synchronized
    fun save(entry: StoredFile, character: CharacterFile) {
        // Without this a save would quietly write the file again (app storage) or fail in a confusing way (a shared folder).
        if (!storage.exists(entry.id)) throw FileMissingException()
        if (backedUp.add(entry.id)) {
            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date())
            storage.open(entry.id).use { i -> File(dir, entry.name.removeSuffix(".chum5") + "-" + stamp + ".chum5").outputStream().use { i.copyTo(it) } }
        }
        storage.overwrite(entry.id).use { CharacterIo.write(character, it) }
        summaryCache.remove(entry.id)
    }

    fun load(id: String): CharacterFile = storage.open(id).use { CharacterIo.read(it) }

    /**
     * Copy a file from elsewhere into storage. The content is parsed first, so a file that
     * is not a Chummer character is rejected instead of being saved.
     */
    @Synchronized
    fun import(source: Uri, displayName: String?): StoredFile {
        val bytes = context.contentResolver.openInputStream(source)?.use { it.readBytes() } ?: error("Cannot read the file")
        val parsed = try {
            CharacterIo.read(bytes.inputStream())
        } catch (e: Exception) {
            error("Not a valid Chummer character file (${e.message ?: e.javaClass.simpleName})")
        }
        check(parsed.root.tagName == "character") { "Not a Chummer character file" }
        val name = displayName?.takeIf { it.isNotBlank() } ?: parsed.name.ifBlank { "character" }
        val (id, out) = storage.create(name)
        out.use { it.write(bytes) }
        summaryCache.clear()
        return storage.list().first { it.id == id }
    }

    /** Whether the file starts like a zip, so a backup sent to the app is told apart from a single character. */
    fun isZip(source: Uri): Boolean = try {
        context.contentResolver.openInputStream(source)?.use { i ->
            val head = ByteArray(4)
            var n = 0
            while (n < head.size) { val r = i.read(head, n, head.size - n); if (r < 0) break; n += r }
            Backup.looksLikeZip(head, n)
        } ?: false
    } catch (e: Exception) {
        false
    }

    private fun backupsDir() = File(context.filesDir, "backups")

    /**
     * Build the backup zip in the cache folder, streaming each file, and return it. Holds every character and settings file
     * in the active storage plus the private earlier copies; never the game data or the crash report.
     */
    @Synchronized
    fun buildBackup(manifest: String, onProgress: (Int, Int) -> Unit): File {
        val sources = ArrayList<Backup.Source>()
        for (f in storage.list().sortedBy { it.name.lowercase() }) sources += Backup.Source(Backup.Kind.CHARACTER, f.name) { storage.open(f.id) }
        for (f in storage.listSettingsFiles().sortedBy { it.name.lowercase() }) sources += Backup.Source(Backup.Kind.SETTINGS, f.name) { storage.open(f.id) }
        for (f in backupsDir().listFiles { x -> x.isFile && x.name.endsWith(".chum5", true) }.orEmpty().sortedBy { it.name.lowercase() })
            sources += Backup.Source(Backup.Kind.EARLIER, f.name) { f.inputStream().buffered() }
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.ROOT).format(java.util.Date())
        val zip = File(dir, "hgCOMMLINK-backup-$stamp.zip")
        try {
            zip.outputStream().buffered().use { Backup.write(it, manifest, sources, onProgress) }
        } catch (e: Exception) {
            zip.delete()
            throw e
        }
        return zip
    }

    /** A share intent for a backup zip built by [buildBackup]. */
    fun backupShareIntent(zip: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", zip)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Copy a built backup to a place the player chose with the system file picker. */
    fun saveBackupTo(zip: File, target: Uri) {
        val out = context.contentResolver.openOutputStream(target, "wt") ?: error("Cannot write there")
        out.use { o -> zip.inputStream().use { it.copyTo(o) } }
    }

    /** List what a backup zip holds, before anything is written. */
    fun inspectBackup(source: Uri): Backup.Contents {
        val input = context.contentResolver.openInputStream(source) ?: error("Cannot read the file")
        val contents = input.use { Backup.inspect(it.buffered()) }
        check(!contents.isEmpty) { Backup.NOTHING_TO_RESTORE }
        return contents
    }

    /**
     * Restore from a backup zip: parse each character first (a damaged one is reported, not stored), skip a file whose name
     * and content already match one in storage, rename on a name clash, and put settings files beside them. [includeEarlier]
     * adds the earlier copies from the backups folder as characters too.
     */
    @Synchronized
    fun restoreBackup(source: Uri, includeEarlier: Boolean): RestoreResult {
        val input = context.contentResolver.openInputStream(source) ?: error("Cannot read the file")
        var characters = 0; var same = 0; var settings = 0
        val problems = ArrayList<String>()
        val existingChars = storage.list()
        val existingSettings = storage.listSettingsFiles()
        fun identical(files: List<StoredFile>, name: String, bytes: ByteArray) =
            files.filter { it.name.equals(name, true) && it.size == bytes.size.toLong() }
                .any { runCatching { storage.open(it.id).use { i -> i.readBytes().contentEquals(bytes) } }.getOrDefault(false) }
        input.use {
            Backup.read(it.buffered()) { item ->
                try {
                    when (item.kind) {
                        Backup.Kind.CHARACTER, Backup.Kind.EARLIER -> {
                            if (item.kind == Backup.Kind.EARLIER && !includeEarlier) return@read
                            val parsed = try { CharacterIo.read(item.bytes.inputStream()) } catch (e: Exception) {
                                error("not a valid character (${e.message ?: e.javaClass.simpleName})")
                            }
                            check(parsed.root.tagName == "character") { "not a Chummer character file" }
                            if (identical(existingChars, item.name, item.bytes)) same++
                            else { storage.create(item.name).second.use { o -> o.write(item.bytes) }; characters++ }
                        }
                        Backup.Kind.SETTINGS -> {
                            if (identical(existingSettings, item.name, item.bytes)) same++
                            else { storage.createSettings(item.name).second.use { o -> o.write(item.bytes) }; settings++ }
                        }
                    }
                } catch (e: Exception) {
                    problems += "${item.name}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
        summaryCache.clear()
        return RestoreResult(characters, same, settings, problems)
    }

    fun exists(id: String): Boolean = storage.exists(id)

    @Synchronized
    fun delete(id: String): Boolean = storage.delete(id).also { summaryCache.remove(id) }

    /** A share intent for the character, copied to the app cache and exposed through a FileProvider. */
    fun shareIntent(entry: StoredFile): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val copy = File(dir, entry.name)
        storage.open(entry.id).use { i -> copy.outputStream().use { i.copyTo(it) } }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** A share intent for the sheet as an HTML page, written to the app cache and exposed through a FileProvider. */
    fun sheetHtmlIntent(fileName: String, html: String): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val base = fileName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "character" }
        val file = File(dir, "$base.html").apply { writeText(html, Charsets.UTF_8) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
