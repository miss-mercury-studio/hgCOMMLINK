package studio.missmercury.hgcommlink.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** One character file in storage. [id] is a path (app folder) or a document URI (shared folder). */
data class StoredFile(val id: String, val name: String, val modified: Long, val size: Long)

/** A subfolder of the characters folder and the `.xml` files directly inside it. */
class StoredFolder(val name: String, val files: List<StoredFile>)

/**
 * Where .chum5 files live. Characters are plain files so they can be moved, backed up,
 * synced by any tool and opened in desktop Chummer.
 */
interface CharacterStorage {
    val label: String
    fun list(): List<StoredFile>
    fun open(id: String): InputStream

    /** `.xml` files kept beside the characters: Chummer settings profiles exported from desktop Chummer. */
    fun listSettingsFiles(): List<StoredFile>

    /** Subfolders beside the characters, each with its `.xml` files: campaign custom data kept as a folder with a `manifest.xml`. */
    fun listCustomFolders(): List<StoredFolder>

    /** Create a new file (the name is made unique) and return its id and an output stream. */
    fun create(name: String): Pair<String, OutputStream>

    /** Like [create] for a settings `.xml` file: the name keeps its extension and is made unique. */
    fun createSettings(name: String): Pair<String, OutputStream>
    fun overwrite(id: String): OutputStream
    fun delete(id: String): Boolean

    /** Whether the file is still there (it may have been deleted from outside the app, with a file manager or a sync app). */
    fun exists(id: String): Boolean
}

private const val EXT = ".chum5"

private val UNSAFE_NAME_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

/** Keeps the file name safe and ending in .chum5. */
fun safeFileName(name: String): String {
    val base = name.removeSuffix(EXT).replace(UNSAFE_NAME_CHARS, "_").trim().ifEmpty { "character" }
    return base + EXT
}

/** The name with " (2)", " (3)" ... before the extension until [taken] says it is free. */
fun uniqueName(name: String, taken: (String) -> Boolean): String {
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    var candidate = name
    var n = 2
    while (taken(candidate)) candidate = name.substring(0, dot) + " (" + n++ + ")" + name.substring(dot)
    return candidate
}

/** Keeps a settings file name safe and ending in .xml. */
fun safeSettingsName(name: String): String =
    name.removeSuffix(".xml").removeSuffix(".XML").replace(UNSAFE_NAME_CHARS, "_").trim().ifEmpty { "settings" } + ".xml"

/** The app's private folder; works with no setup and needs no permissions. */
class AppFolderStorage(private val dir: File) : CharacterStorage {
    init {
        dir.mkdirs()
    }

    override val label get() = "App storage"

    override fun list() = dir.listFiles { f -> f.isFile && f.name.endsWith(EXT, true) }.orEmpty()
        .map { StoredFile(it.absolutePath, it.name, it.lastModified(), it.length()) }

    override fun open(id: String): InputStream = File(id).inputStream().buffered()

    override fun listSettingsFiles() = dir.listFiles { f -> f.isFile && f.name.endsWith(".xml", true) }.orEmpty()
        .map { StoredFile(it.absolutePath, it.name, it.lastModified(), it.length()) }

    override fun listCustomFolders() = dir.listFiles { f -> f.isDirectory }.orEmpty().map { d ->
        StoredFolder(d.name, d.listFiles { f -> f.isFile && f.name.endsWith(".xml", true) }.orEmpty()
            .map { StoredFile(it.absolutePath, it.name, it.lastModified(), it.length()) })
    }

    override fun create(name: String): Pair<String, OutputStream> {
        val safe = safeFileName(name)
        var f = File(dir, safe)
        var n = 2
        while (f.exists()) f = File(dir, safe.removeSuffix(EXT) + " (" + n++ + ")" + EXT)
        return f.absolutePath to f.outputStream().buffered()
    }

    override fun createSettings(name: String): Pair<String, OutputStream> {
        val f = File(dir, uniqueName(safeSettingsName(name)) { File(dir, it).exists() })
        return f.absolutePath to f.outputStream().buffered()
    }

    override fun overwrite(id: String): OutputStream = File(id).outputStream().buffered()
    override fun delete(id: String) = File(id).delete()
    override fun exists(id: String) = File(id).isFile
}

/** A folder the user picked with the system file picker (device, SD card, Drive, ...). */
class TreeStorage(private val context: Context, private val tree: Uri) : CharacterStorage {
    private val root get() = DocumentFile.fromTreeUri(context, tree)
    override val label get() = root?.name ?: "Shared folder"

    override fun list(): List<StoredFile> = root?.listFiles().orEmpty()
        .filter { it.isFile && it.name?.endsWith(EXT, true) == true }
        .map { StoredFile(it.uri.toString(), it.name.orEmpty(), it.lastModified(), it.length()) }

    override fun listSettingsFiles(): List<StoredFile> = root?.listFiles().orEmpty()
        .filter { it.isFile && it.name?.endsWith(".xml", true) == true }
        .map { StoredFile(it.uri.toString(), it.name.orEmpty(), it.lastModified(), it.length()) }

    override fun listCustomFolders(): List<StoredFolder> = root?.listFiles().orEmpty().filter { it.isDirectory }.map { d ->
        StoredFolder(d.name.orEmpty(), d.listFiles()
            .filter { it.isFile && it.name?.endsWith(".xml", true) == true }
            .map { StoredFile(it.uri.toString(), it.name.orEmpty(), it.lastModified(), it.length()) })
    }

    override fun open(id: String): InputStream =
        context.contentResolver.openInputStream(Uri.parse(id))?.buffered() ?: error("Cannot open $id")

    override fun create(name: String): Pair<String, OutputStream> {
        val dir = root ?: error("Folder is no longer available")
        val safe = safeFileName(name)
        var candidate = safe
        var n = 2
        while (dir.findFile(candidate) != null) candidate = safe.removeSuffix(EXT) + " (" + n++ + ")" + EXT
        // A generic MIME type keeps providers from appending their own extension to the name.
        val doc = dir.createFile("application/octet-stream", candidate) ?: error("Cannot create $candidate")
        val out = context.contentResolver.openOutputStream(doc.uri, "wt") ?: error("Cannot write $candidate")
        return doc.uri.toString() to out.buffered()
    }

    override fun createSettings(name: String): Pair<String, OutputStream> {
        val dir = root ?: error("Folder is no longer available")
        val candidate = uniqueName(safeSettingsName(name)) { dir.findFile(it) != null }
        val doc = dir.createFile("application/octet-stream", candidate) ?: error("Cannot create $candidate")
        val out = context.contentResolver.openOutputStream(doc.uri, "wt") ?: error("Cannot write $candidate")
        return doc.uri.toString() to out.buffered()
    }

    override fun overwrite(id: String): OutputStream =
        context.contentResolver.openOutputStream(Uri.parse(id), "wt")?.buffered() ?: error("Cannot write $id")

    override fun delete(id: String) = DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(id))
    override fun exists(id: String) = runCatching { DocumentFile.fromSingleUri(context, Uri.parse(id))?.exists() == true }.getOrDefault(false)
}
