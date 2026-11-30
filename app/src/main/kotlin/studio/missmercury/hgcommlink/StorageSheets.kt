package studio.missmercury.hgcommlink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import chummer.core.Backup
import studio.missmercury.hgcommlink.ui.DrainAmber
import studio.missmercury.hgcommlink.ui.MutedSilver
import studio.missmercury.hgcommlink.ui.TerminalButton
import studio.missmercury.hgcommlink.ui.TerminalCard
import studio.missmercury.hgcommlink.ui.TerminalSheet

private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** The line above the list while characters live in app storage, where an uninstall deletes them. */
@Composable
fun StorageWarning(onChooseFolder: () -> Unit, onDismiss: () -> Unit) {
    TerminalCard(title = "KEPT IN APP STORAGE", accent = DrainAmber) {
        Text("Characters kept here are deleted if the app is uninstalled. Keep them in a folder instead.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton("Choose folder", onChooseFolder, Modifier.weight(1f), accent = DrainAmber)
            TerminalButton("Dismiss", onDismiss, Modifier.weight(1f))
        }
    }
}

/** After a folder is chosen while app storage still holds files: offer to carry them over. */
@Composable
fun MoveFilesSheet(count: Int, onMove: () -> Unit, onKeep: () -> Unit) {
    TerminalSheet("Move your characters?", onKeep) { close ->
        Text("App storage still holds ${plural(count, "file")}. Move them into the folder you chose? Each one is copied and checked before the original is deleted.")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton("Move them", { close(); onMove() }, Modifier.weight(1f), filled = true)
            TerminalButton("Leave them", { close() }, Modifier.weight(1f))
        }
    }
}

/** Menu, "Use app storage": it only switches; files already in the folder stay there. */
@Composable
fun UseAppStorageSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    TerminalSheet("Use app storage?", onDismiss) { close ->
        Text("This only switches. Your characters in the folder are not moved or deleted, and they leave this list until you choose the folder again. Characters kept in app storage are deleted if the app is uninstalled.")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton("Switch", { close(); onConfirm() }, Modifier.weight(1f), filled = true)
            TerminalButton("Cancel", { close() }, Modifier.weight(1f))
        }
    }
}

/** The backup zip is built: share it or save it with the system file picker. */
@Composable
fun BackupReadySheet(fileName: String, onShare: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    TerminalSheet("Backup ready", onDismiss) { close ->
        Text(fileName, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        Text("Every character, settings file and earlier copy is in this one zip. Keep it somewhere that is not this phone.")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton("Share", { onShare() }, Modifier.weight(1f), filled = true)
            TerminalButton("Save to…", { onSave() }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        TerminalButton("Done", { close() }, Modifier.fillMaxWidth())
    }
}

/** What a backup zip holds, before anything is written. */
@Composable
fun RestoreSheet(contents: Backup.Contents, busy: Boolean, onRestore: (includeEarlier: Boolean) -> Unit, onDismiss: () -> Unit) {
    var includeEarlier by remember { mutableStateOf(false) }
    TerminalSheet("Restore from backup", onDismiss) { close ->
        contents.manifest?.lineSequence()?.firstOrNull { it.startsWith("created:") }?.let { Text("Made ${it.removePrefix("created:").trim()}", style = MaterialTheme.typography.labelMedium) }
        Text("${plural(contents.characters.size, "character")}${if (contents.settings.isNotEmpty()) " and " + plural(contents.settings.size, "settings file") else ""} will be added to your characters. A character already here with the same name and content is skipped; one with the same name but different content is kept beside it as \"Name (2)\".")
        if (contents.earlier.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(includeEarlier, { includeEarlier = it })
                Text("Also add ${plural(contents.earlier.size, "earlier copy", "earlier copies")} from the backups folder")
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton(if (busy) "Restoring…" else "Restore", { onRestore(includeEarlier) }, Modifier.weight(1f), filled = true, enabled = !busy)
            TerminalButton("Cancel", { close() }, Modifier.weight(1f), enabled = !busy)
        }
    }
}

/** First launch: ask the player to keep characters in a folder. App storage is a small text link that asks again before it is taken. */
@Composable
fun WelcomeScreen(onChooseFolder: () -> Unit, onUseAppStorage: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Where should your characters live?", style = MaterialTheme.typography.titleLarge)
        Text("Pick a folder on your phone, an SD card or a cloud drive. Your characters are kept there as ordinary files, so they survive an uninstall and move to a new phone, and any backup or sync app can reach them.")
        TerminalButton("Choose a folder", onChooseFolder, Modifier.fillMaxWidth(), filled = true)
        Text(
            "Use app storage instead",
            Modifier.clickable { confirm = true }.padding(vertical = 8.dp),
            style = MaterialTheme.typography.labelSmall, color = MutedSilver,
        )
    }
    if (confirm) {
        TerminalSheet("Use app storage?", { confirm = false }, accent = DrainAmber) { close ->
            Text("Characters kept in app storage are deleted if the app is uninstalled, and are not on a new phone. A folder keeps them safe.")
            Spacer(Modifier.height(12.dp))
            TerminalButton("Choose a folder", { close(); onChooseFolder() }, Modifier.fillMaxWidth(), filled = true)
            Spacer(Modifier.height(8.dp))
            Text("Use app storage anyway", Modifier.clickable { close(); onUseAppStorage() }.padding(vertical = 8.dp), style = MaterialTheme.typography.labelSmall, color = MutedSilver)
        }
    }
}

/** The storage options in one place: where characters are kept, and getting them off the phone and back. */
@Composable
fun ManageStorageSheet(
    location: String, isSharedFolder: Boolean, backupBusy: String?,
    onChooseFolder: () -> Unit, onUseAppStorage: () -> Unit, onBackUp: () -> Unit, onRestore: () -> Unit, onDismiss: () -> Unit,
) {
    TerminalSheet("Manage storage", onDismiss) { close ->
        Text("Characters are kept in: $location", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TerminalButton(if (isSharedFolder) "Choose another folder" else "Choose a shared folder", { close(); onChooseFolder() }, Modifier.fillMaxWidth(), filled = !isSharedFolder)
            if (isSharedFolder) TerminalButton("Use app storage", { close(); onUseAppStorage() }, Modifier.fillMaxWidth())
            TerminalButton(backupBusy ?: "Back up characters", { close(); onBackUp() }, Modifier.fillMaxWidth(), enabled = backupBusy == null)
            TerminalButton("Restore from backup", { close(); onRestore() }, Modifier.fillMaxWidth())
        }
    }
}
