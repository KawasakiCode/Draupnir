package app.financetracker.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financetracker.backup.BackupCrypto
import app.financetracker.backup.BackupFile
import app.financetracker.backup.BackupManager
import app.financetracker.backup.NotABackupException
import app.financetracker.backup.UnsupportedBackupException
import app.financetracker.backup.WrongPasswordException
import app.financetracker.backup.summary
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

    /** One-off result message for the snackbar. */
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
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.fileChosen(it) }
    return { launcher.launch(arrayOf("*/*")) }
}

/** The dialogs of the import flow (password, preview with warning) plus the progress dialog. */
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
        AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text("Replace your data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Backup from $date", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${s.accounts} accounts · ${s.transactions} transactions\n" +
                            "${s.categories} categories · ${s.budgets} budgets · currency ${s.currencyCode}",
                    )
                    Text(
                        "Importing deletes everything currently in the app (accounts, transactions, " +
                            "categories, budgets and settings) and replaces it with this backup. This can't be undone.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmRestore(onRestored) }) {
                    Text("Replace my data", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = vm::cancelImport) { Text("Cancel") } },
        )
    }

    vm.busy?.let { text ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Text(text, modifier = Modifier.padding(start = 16.dp))
                }
            },
            confirmButton = {},
        )
    }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (visible) "Hide password" else "Show password",
                            )
                        }
                    },
                    supportingText = {
                        if (requireConfirmation) Text("At least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters (${password.length})")
                    },
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (requireConfirmation) {
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it },
                        label = { Text("Repeat password") },
                        singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = mismatch,
                        supportingText = { if (mismatch) Text("Passwords don't match") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = canConfirm, onClick = { onConfirm(password) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    vm: BackupViewModel = koinViewModel(),
    autoVm: AutoBackupViewModel = koinViewModel(),
) {
    val snackbar = remember { SnackbarHostState() }
    var askExportPassword by remember { mutableStateOf(false) }
    val createFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { vm.export(it) }
    val pickImport = rememberImportPicker(vm)

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    LaunchedEffect(autoVm.message) {
        autoVm.message?.let {
            snackbar.showSnackbar(it)
            autoVm.message = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & restore") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Backups are encrypted with a password you choose. Without that password nobody can read " +
                    "them, not even this app. Save them somewhere off this phone, like a USB drive or your " +
                    "own cloud folder.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Saves all accounts, categories, transactions, budgets and settings to one encrypted file.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { askExportPassword = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Export backup")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Restores a backup file. Everything currently in the app is replaced.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = pickImport, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Import backup")
                    }
                }
            }
            AutoBackupSection(autoVm)
        }
    }

    if (askExportPassword) {
        PasswordDialog(
            title = "Protect your backup",
            text = "Choose a password. You'll need it to restore this backup. If you forget it, the " +
                "backup can't be opened: there is no reset.",
            confirmLabel = "Choose location",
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
