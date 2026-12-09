package app.financetracker.ui.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.backup.AutoBackupFrequency
import app.financetracker.backup.AutoBackupRunner
import app.financetracker.backup.AutoBackupScheduler
import app.financetracker.backup.PasswordVault
import app.financetracker.data.prefs.AutoBackupConfig
import app.financetracker.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class AutoBackupViewModel(
    private val context: Context,
    private val settings: SettingsRepository,
    private val runner: AutoBackupRunner,
    private val scheduler: AutoBackupScheduler,
    private val vault: PasswordVault,
) : ViewModel() {
    val config: StateFlow<AutoBackupConfig> =
        settings.autoBackup.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoBackupConfig())

    var running by mutableStateOf(false)
        private set

    /** One-off result message for the screen's snackbar. */
    var message by mutableStateOf<String?>(null)

    fun folderName(uri: String?): String? =
        uri?.let { runCatching { DocumentFile.fromTreeUri(context, Uri.parse(it))?.name }.getOrNull() }

    fun setFrequency(frequency: AutoBackupFrequency) = viewModelScope.launch {
        settings.setAutoBackupFrequency(frequency)
        scheduler.apply(frequency)
        runIfDue()
    }

    /** Makes the first backup as soon as setup is complete, instead of at the next daily check. */
    private suspend fun runIfDue() {
        if (running) return
        running = true
        when (val outcome = runner.run(force = false)) {
            is AutoBackupRunner.Outcome.Saved -> message = "Automatic backups are on. Saved ${outcome.fileName}"
            is AutoBackupRunner.Outcome.Failed -> message = outcome.reason
            AutoBackupRunner.Outcome.NotDue -> Unit
        }
        running = false
    }

    fun folderChosen(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            // Keep access after restarts; drop the grant for the previous folder.
            context.contentResolver.takePersistableUriPermission(uri, flags)
            config.value.folderUri?.takeIf { it != uri.toString() }?.let { old ->
                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
            }
            settings.setAutoBackupFolder(uri.toString())
            runIfDue()
        }
    }

    fun setPassword(password: String) = viewModelScope.launch {
        settings.setAutoBackupPassword(withContext(Dispatchers.Default) { vault.encrypt(password) })
        message = "Password saved for automatic backups."
        runIfDue()
    }

    fun backUpNow() {
        if (running) return
        viewModelScope.launch {
            running = true
            message = when (val outcome = runner.run(force = true)) {
                is AutoBackupRunner.Outcome.Saved -> "Saved ${outcome.fileName}"
                is AutoBackupRunner.Outcome.Failed -> outcome.reason
                AutoBackupRunner.Outcome.NotDue -> null
            }
            running = false
        }
    }
}

private val whenFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** The "Automatic backups" card on the Backup & restore screen. */
@Composable
fun AutoBackupSection(vm: AutoBackupViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    var pickFrequency by remember { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.folderChosen(it) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Automatic backups", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                "Saves an encrypted backup to a folder you choose, on a schedule. Pick a folder that a sync app " +
                    "copies off the phone (Syncthing, Nextcloud, your PC) to be safe if the phone is lost. The newest " +
                    "${AutoBackupRunner.KEEP} automatic backups are kept; older ones are deleted.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SetupRow(Icons.Outlined.Schedule, "Frequency", config.frequency.label) { pickFrequency = true }
            SetupRow(Icons.Outlined.Folder, "Folder", vm.folderName(config.folderUri) ?: "Not chosen") { pickFolder.launch(null) }
            SetupRow(Icons.Outlined.Key, "Password", if (config.encryptedPassword != null) "Saved on this phone" else "Not set") {
                askPassword = true
            }

            StatusText(config)

            FilledTonalButton(
                onClick = vm::backUpNow,
                enabled = config.isReady && !vm.running,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) { Text(if (vm.running) "Backing up…" else "Back up now") }
        }
    }

    if (pickFrequency) {
        AlertDialog(
            onDismissRequest = { pickFrequency = false },
            title = { Text("Back up automatically") },
            text = {
                Column {
                    AutoBackupFrequency.entries.forEach { f ->
                        ListItem(
                            modifier = Modifier.selectable(selected = config.frequency == f) {
                                vm.setFrequency(f)
                                pickFrequency = false
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { RadioButton(selected = config.frequency == f, onClick = null) },
                            headlineContent = { Text(f.label) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickFrequency = false }) { Text("Close") } },
        )
    }

    if (askPassword) {
        PasswordDialog(
            title = "Automatic backup password",
            text = "Automatic backups are encrypted with this password. It is kept on this phone, locked by " +
                "Android's secure key storage, so backups can run on their own. You'll need it to restore one. " +
                "Changing it only affects new backups.",
            confirmLabel = "Save",
            requireConfirmation = true,
            error = null,
            onConfirm = {
                askPassword = false
                vm.setPassword(it)
            },
            onDismiss = { askPassword = false },
        )
    }
}

@Composable
private fun SetupRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
    )
}

@Composable
private fun StatusText(config: AutoBackupConfig) {
    val zone = ZoneId.systemDefault()
    val lines = buildList {
        if (config.frequency != AutoBackupFrequency.OFF && !config.isReady) {
            add("Choose a folder and a password to start." to true)
        }
        config.lastSuccessAt?.let { at ->
            val time = Instant.ofEpochMilli(at).atZone(zone)
            add("Last backup: ${time.format(whenFormat)}" to false)
            config.frequency.nextAfter(time.toLocalDate())?.let { add("Next: around ${it.format(dayFormat)}" to false) }
        }
        config.lastError?.let { add("Last attempt failed: $it" to true) }
    }
    if (lines.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        lines.forEach { (text, isError) ->
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
