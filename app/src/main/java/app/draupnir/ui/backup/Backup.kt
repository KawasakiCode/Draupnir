package app.draupnir.ui.backup

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.draupnir.backup.BackupCrypto
import app.draupnir.backup.BackupFile
import app.draupnir.backup.BackupManager
import app.draupnir.backup.NotABackupException
import app.draupnir.backup.UnsupportedBackupException
import app.draupnir.backup.WrongPasswordException
import app.draupnir.backup.summary
import app.draupnir.backup.CsvExport
import app.draupnir.security.rememberPickerLauncher
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.BusyAlert
import app.draupnir.ui.design.FieldBox
import app.draupnir.ui.design.IconRowInset
import app.draupnir.ui.design.IconTile
import app.draupnir.ui.design.ListRow
import app.draupnir.ui.design.LocalOverlays
import app.draupnir.ui.design.Section
import app.draupnir.ui.theme.AppTheme
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class BackupViewModel(private val manager: BackupManager) : ViewModel() {
    /** Non-null while a slow step runs; shown in a blocking progress dialog. */
    var busy by mutableStateOf<String?>(null)
        private set

    /** One-off result message, shown as a toast. */
    var message by mutableStateOf<String?>(null)

    // ---- Export ----
    private var exportPassword: String? = null

    val suggestedFileName: String get() = manager.suggestedFileName()

    fun rememberExportPassword(password: String) { exportPassword = password }

    fun export(uri: Uri?) {
        val password = exportPassword
        exportPassword = null
        if (uri == null || password == null) return
        viewModelScope.launch {
            busy = "Encrypting backup…"
            message = try {
                manager.exportTo(uri, password)
                "Backup saved. Keep the password safe: it's the only way to open it."
            } catch (e: Exception) {
                "Couldn't save the backup: ${e.message ?: "unknown error"}"
            }
            busy = null
        }
    }

    // ---- CSV ----
    val suggestedCsvName: String get() = CsvExport.fileName()

    fun exportCsv(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            busy = "Exporting…"
            message = try {
                val count = manager.exportCsvTo(uri)
                "Exported $count transaction${if (count == 1) "" else "s"}."
            } catch (e: Exception) {
                "Couldn't export: ${e.message ?: "unknown error"}"
            }
            busy = null
        }
    }

    // ---- Import ----
    /** File picked and waiting for its password. */
    var importUri by mutableStateOf<Uri?>(null)
        private set
    var importError by mutableStateOf<String?>(null)
        private set

    /** Decrypted backup waiting for the user to confirm replacing their data. */
    var preview by mutableStateOf<BackupFile?>(null)
        private set

    fun fileChosen(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            if (manager.looksLikeBackup(uri)) {
                importError = null
                importUri = uri
            } else {
                message = NotABackupException().message
            }
        }
    }

    fun unlock(password: String) {
        val uri = importUri ?: return
        viewModelScope.launch {
            busy = "Decrypting backup…"
            try {
                preview = manager.readBackup(uri, password)
                importUri = null
                importError = null
            } catch (e: WrongPasswordException) {
                importError = e.message
            } catch (e: NotABackupException) {
                importError = e.message
            } catch (e: UnsupportedBackupException) {
                importError = e.message
            } catch (e: Exception) {
                importError = "Couldn't read the file: ${e.message ?: "unknown error"}"
            }
            busy = null
        }
    }

    fun cancelImport() {
        importUri = null
        importError = null
        preview = null
    }

    fun confirmRestore(onRestored: () -> Unit) {
        val file = preview ?: return
        viewModelScope.launch {
            busy = "Restoring…"
            try {
                manager.restore(file)
                preview = null
                message = "Backup restored."
                onRestored()
            } catch (e: Exception) {
                message = "Restore failed, your data was not changed: ${e.message ?: "unknown error"}"
            }
            busy = null
        }
    }
}

/** Returns a function that opens the file picker to start an import. */
@Composable
fun rememberImportPicker(vm: BackupViewModel): () -> Unit {
    val launcher = rememberPickerLauncher(ActivityResultContracts.OpenDocument()) { vm.fileChosen(it) }
    return { launcher.launch(arrayOf("*/*")) }
}

/** The dialogs of the import flow (password, preview with warning) plus the progress panel. */
@Composable
fun BackupDialogs(vm: BackupViewModel, onRestored: () -> Unit = {}) {
    if (vm.importUri != null) {
        PasswordDialog(
            title = "Backup password",
            text = "Enter the password this backup was created with.",
            confirmLabel = "Unlock",
            requireConfirmation = false,
            error = vm.importError,
            onConfirm = vm::unlock,
            onDismiss = vm::cancelImport,
        )
    }

    vm.preview?.let { file ->
        val s = file.summary()
        val date = Instant.ofEpochMilli(s.createdAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
        val c = AppTheme.colors
        AppAlert(
            title = "Replace your data?",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { vm.cancelImport() },
                AlertAction("Replace", ActionStyle.Destructive) { vm.confirmRestore(onRestored) },
            ),
        ) {
            Text("Backup from $date", style = AppTheme.type.subheadline.copy(fontWeight = FontWeight.SemiBold), color = c.label)
            Text(
                "${s.accounts} accounts · ${s.transactions} transactions\n" +
                    "${s.categories} categories · ${s.budgets} budgets · ${s.currencyCode}",
                style = AppTheme.type.subheadline,
                color = c.secondaryLabel,
            )
            Text(
                "Everything currently in the app is deleted and replaced with this backup. This can't be undone.",
                style = AppTheme.type.subheadline,
                color = c.expense,
            )
        }
    }

    vm.busy?.let { BusyAlert(it) }
}

@Composable
fun PasswordDialog(
    title: String,
    text: String,
    confirmLabel: String,
    requireConfirmation: Boolean,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val tooShort = requireConfirmation && password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    val mismatch = requireConfirmation && repeat.isNotEmpty() && repeat != password
    val canConfirm = password.isNotEmpty() && !tooShort && (!requireConfirmation || repeat == password)
    val transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    val c = AppTheme.colors

    AppAlert(
        title = title,
        message = text,
        actions = listOf(
            AlertAction("Cancel", ActionStyle.Cancel, onClick = onDismiss),
            AlertAction(confirmLabel, ActionStyle.Primary, enabled = canConfirm) { onConfirm(password) },
        ),
    ) {
        FieldBox {
            AppTextField(
                password,
                { password = it },
                "Password",
                visualTransformation = transformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = error != null,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (visible) "Hide password" else "Show password",
                tint = c.secondaryLabel,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { visible = !visible },
            )
        }
        if (requireConfirmation) {
            FieldBox {
                AppTextField(
                    repeat,
                    { repeat = it },
                    "Repeat password",
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = mismatch,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                when {
                    mismatch -> "Passwords don't match"
                    else -> "At least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters (${password.length})"
                },
                style = AppTheme.type.footnote,
                color = if (mismatch) c.expense else c.secondaryLabel,
            )
        }
        error?.let { Text(it, style = AppTheme.type.footnote, color = c.expense) }
    }
}

@Composable
fun BackupScreen(
    onBack: () -> Unit,
    vm: BackupViewModel = koinViewModel(),
    autoVm: AutoBackupViewModel = koinViewModel(),
) {
    val overlays = LocalOverlays.current
    var askExportPassword by remember { mutableStateOf(false) }
    val createFile = rememberPickerLauncher(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { vm.export(it) }
    val pickImport = rememberImportPicker(vm)
    val createCsv = rememberPickerLauncher(ActivityResultContracts.CreateDocument("text/csv")) { vm.exportCsv(it) }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            overlays.toast(it)
            vm.message = null
        }
    }
    LaunchedEffect(autoVm.message) {
        autoVm.message?.let {
            overlays.toast(it)
            autoVm.message = null
        }
    }

    AppScreen(title = "Backup & Restore", onBack = onBack) {
        item {
            Text(
                "Backups are encrypted with a password you choose. Without it nobody can read them, not even this " +
                    "app. Keep them somewhere off this phone, like a USB drive or your own cloud folder.",
                style = AppTheme.type.subheadline,
                color = AppTheme.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            Section(header = "Manual backup", separatorInset = IconRowInset) {
                ListRow(
                    "Export Backup",
                    subtitle = "All accounts, categories, transactions, budgets and settings in one encrypted file",
                    leading = { IconTile(Icons.Rounded.Download, Color(0xFF007AFF)) },
                    chevron = true,
                    onClick = { askExportPassword = true },
                )
                ListRow(
                    "Import Backup",
                    subtitle = "Replaces everything currently in the app",
                    leading = { IconTile(Icons.Rounded.Upload, Color(0xFFFF9500)) },
                    chevron = true,
                    onClick = pickImport,
                )
            }
        }
        item {
            Section(
                header = "Spreadsheet",
                footer = "Every transaction in a file that Excel, Google Sheets or Numbers can open. " +
                    "It is not encrypted: anyone who gets the file can read it.",
                separatorInset = IconRowInset,
            ) {
                ListRow(
                    "Export as CSV",
                    leading = { IconTile(Icons.Rounded.TableChart, Color(0xFF34C759)) },
                    chevron = true,
                    onClick = { createCsv.launch(vm.suggestedCsvName) },
                )
            }
        }
        item { AutoBackupSection(autoVm) }
    }

    if (askExportPassword) {
        PasswordDialog(
            title = "Protect your backup",
            text = "You'll need this password to restore the backup. If you forget it, the backup can't be opened: " +
                "there is no reset.",
            confirmLabel = "Continue",
            requireConfirmation = true,
            error = null,
            onConfirm = {
                askExportPassword = false
                vm.rememberExportPassword(it)
                createFile.launch(vm.suggestedFileName)
            },
            onDismiss = { askExportPassword = false },
        )
    }

    BackupDialogs(vm)
}
