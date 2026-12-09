package app.financetracker.ui.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import app.financetracker.security.rememberPickerLauncher
import app.financetracker.ui.design.ActionRow
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.IconTile
import app.financetracker.ui.design.ListRow
import app.financetracker.ui.design.OptionSheet
import app.financetracker.ui.design.Section
import app.financetracker.ui.theme.AppTheme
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

    /** One-off result message, shown as a toast. */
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

/** The "Automatic backups" section of the Backup & Restore screen. */
@Composable
fun AutoBackupSection(vm: AutoBackupViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    var pickFrequency by remember { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }
    val pickFolder = rememberPickerLauncher(ActivityResultContracts.OpenDocumentTree()) { vm.folderChosen(it) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column {
            Section(
                header = "Automatic backups",
                separatorInset = IconRowInset,
                footer = "Saves an encrypted backup to a folder you choose. Pick one that a sync app copies off the phone " +
                    "(Syncthing, Nextcloud, your PC). The newest ${AutoBackupRunner.KEEP} automatic backups are kept.",
            ) {
                ListRow(
                    "Frequency",
                    value = config.frequency.label,
                    leading = { IconTile(Icons.Rounded.Schedule, Color(0xFF5856D6)) },
                    chevron = true,
                    onClick = { pickFrequency = true },
                )
                ListRow(
                    "Folder",
                    value = vm.folderName(config.folderUri) ?: "Not chosen",
                    leading = { IconTile(Icons.Rounded.Folder, Color(0xFF30B0C7)) },
                    chevron = true,
                    onClick = { pickFolder.launch(null) },
                )
                ListRow(
                    "Password",
                    value = if (config.encryptedPassword != null) "Saved" else "Not set",
                    leading = { IconTile(Icons.Rounded.Key, Color(0xFF8E8E93)) },
                    chevron = true,
                    onClick = { askPassword = true },
                )
            }
            StatusText(config)
        }
        Section {
            ActionRow(if (vm.running) "Backing Up…" else "Back Up Now", vm::backUpNow, enabled = config.isReady && !vm.running)
        }
    }

    if (pickFrequency) {
        OptionSheet(
            title = "Back Up Automatically",
            options = AutoBackupFrequency.entries,
            selected = config.frequency,
            label = { it.label },
            onSelect = {
                vm.setFrequency(it)
                pickFrequency = false
            },
            onDismissRequest = { pickFrequency = false },
        )
    }

    if (askPassword) {
        PasswordDialog(
            title = "Automatic backup password",
            text = "Kept on this phone, locked by Android's secure key storage, so backups can run on their own. " +
                "You'll need it to restore one. Changing it only affects new backups.",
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
private fun StatusText(config: AutoBackupConfig) {
    val zone = ZoneId.systemDefault()
    val c = AppTheme.colors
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
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)) {
        lines.forEach { (text, isError) ->
            Text(text, style = AppTheme.type.footnote, color = if (isError) c.expense else c.secondaryLabel)
        }
    }
}
