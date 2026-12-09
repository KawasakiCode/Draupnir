package app.financetracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.prefs.AppSettings
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.data.prefs.ThemeMode
import app.financetracker.domain.Money
import app.financetracker.ui.components.CurrencyPickerDialog
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.util.Currency
import java.util.Locale

class SettingsViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<AppSettings?> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun relabelCurrency(newCode: String) = viewModelScope.launch {
        val old = state.value?.currencyCode ?: return@launch
        if (old == newCode) return@launch
        repo.relabelCurrency(old, newCode)
        settings.setCurrency(newCode)
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setTheme(mode) }

    fun wipeAll(onDone: () -> Unit) = viewModelScope.launch {
        repo.wipeAll()
        settings.reset()
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAccounts: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBackup: () -> Unit,
    onDataWiped: () -> Unit,
    vm: SettingsViewModel = koinViewModel(),
) {
    val settings by vm.state.collectAsStateWithLifecycle()
    val s = settings ?: return
    var pickCurrency by remember { mutableStateOf(false) }
    var pendingCurrency by remember { mutableStateOf<String?>(null) }
    var pickTheme by remember { mutableStateOf(false) }
    var wipeStep by remember { mutableStateOf(0) }

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionHeader("General")
            SettingRow(Icons.Outlined.AccountBalanceWallet, "Accounts", "Add, edit or archive accounts", onClick = onOpenAccounts)
            SettingRow(
                Icons.Outlined.CurrencyExchange,
                "Currency",
                "${currencyName(s.currencyCode)} (${s.currencyCode})",
                onClick = { pickCurrency = true },
            )
            SettingRow(Icons.Outlined.Palette, "Theme", s.themeMode.label, onClick = { pickTheme = true })
            SettingRow(Icons.Outlined.Category, "Categories", "Create, rename, recolour or hide categories", onClick = onOpenCategories)

            SectionHeader("Data & security")
            SettingRow(Icons.Outlined.Backup, "Backup & restore", "Password-protected backup files", onClick = onOpenBackup)
            SettingRow(Icons.Outlined.Fingerprint, "App lock", "Coming soon: PIN or fingerprint", enabled = false)
            SettingRow(
                Icons.Outlined.DeleteForever,
                "Erase all data",
                "Delete every account, transaction and setting",
                onClick = { wipeStep = 1 },
            )

            SectionHeader("About")
            SettingRow(
                Icons.Outlined.WifiOff,
                "Offline by design",
                "This app has no internet permission. Your data never leaves this device.",
            )
            SettingRow(Icons.Outlined.Info, "Finance Tracker 0.1.0", "Free and open source software, licensed under GPLv3")
        }
    }

    if (pickCurrency) {
        CurrencyPickerDialog(
            selected = s.currencyCode,
            title = "Change currency",
            onPick = {
                pickCurrency = false
                if (it != s.currencyCode) pendingCurrency = it
            },
            onDismiss = { pickCurrency = false },
        )
    }

    pendingCurrency?.let { newCode ->
        val digitsChange = Money.digits(newCode) != Money.digits(s.currencyCode)
        AlertDialog(
            onDismissRequest = { pendingCurrency = null },
            title = { Text("Change label only?") },
            text = {
                Text(
                    "This changes the currency symbol from ${s.currencyCode} to $newCode. Amounts are NOT converted: " +
                        "${Money.format(100 * pow10(Money.digits(s.currencyCode)), s.currencyCode)} will show as " +
                        "${Money.format(100 * pow10(Money.digits(newCode)), newCode)}." +
                        if (digitsChange) "\n\nThe two currencies use a different number of decimal places, so amounts may be rounded." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.relabelCurrency(newCode)
                    pendingCurrency = null
                }) { Text("Change label") }
            },
            dismissButton = { TextButton(onClick = { pendingCurrency = null }) { Text("Cancel") } },
        )
    }

    if (pickTheme) {
        AlertDialog(
            onDismissRequest = { pickTheme = false },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        ListItem(
                            modifier = Modifier.selectable(selected = s.themeMode == mode) {
                                vm.setTheme(mode)
                                pickTheme = false
                            },
                            leadingContent = { RadioButton(selected = s.themeMode == mode, onClick = null) },
                            headlineContent = { Text(mode.label) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickTheme = false }) { Text("Close") } },
        )
    }

    if (wipeStep > 0) {
        AlertDialog(
            onDismissRequest = { wipeStep = 0 },
            title = { Text(if (wipeStep == 1) "Erase all data?" else "Are you absolutely sure?") },
            text = {
                Text(
                    if (wipeStep == 1) "Every account, transaction, budget and setting will be deleted from this phone."
                    else "There is no cloud copy. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (wipeStep == 1) wipeStep = 2 else {
                        wipeStep = 0
                        vm.wipeAll(onDataWiped)
                    }
                }) { Text(if (wipeStep == 1) "Continue" else "Erase everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { wipeStep = 0 }) { Text("Cancel") } },
        )
    }
}

private fun pow10(n: Int): Long {
    var r = 1L
    repeat(n) { r *= 10 }
    return r
}

private fun currencyName(code: String): String =
    runCatching { Currency.getInstance(code).getDisplayName(Locale.getDefault()) }.getOrDefault(code)

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.5f
    ListItem(
        modifier = if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier,
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)) },
        headlineContent = { Text(title, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)) },
        supportingContent = { Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)) },
    )
    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
}
