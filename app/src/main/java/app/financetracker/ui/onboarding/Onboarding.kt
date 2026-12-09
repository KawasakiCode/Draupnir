package app.financetracker.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.AccountType
import app.financetracker.domain.Money
import androidx.compose.material3.AlertDialog
import app.financetracker.ui.backup.BackupDialogs
import app.financetracker.ui.backup.BackupViewModel
import app.financetracker.ui.backup.rememberImportPicker
import app.financetracker.ui.components.CurrencyPickerDialog
import app.financetracker.ui.components.SelectorField
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.util.Currency
import java.util.Locale

class OnboardingViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    var step by mutableIntStateOf(0)
    var currency by mutableStateOf(
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("EUR"),
    )
    var accountName by mutableStateOf("Main account")
    var accountType by mutableStateOf(AccountType.CHECKING)
    var openingText by mutableStateOf("")
    var sampleData by mutableStateOf(true)
    var busy by mutableStateOf(false)
        private set

    val openingValid: Boolean get() = openingText.isBlank() || Money.parse(openingText, currency) != null

    fun finish(onDone: () -> Unit) {
        if (busy || accountName.isBlank() || !openingValid) return
        busy = true
        viewModelScope.launch {
            repo.setupInitialData(
                currencyCode = currency,
                accountName = accountName.trim(),
                accountType = accountType,
                openingBalance = Money.parse(openingText, currency) ?: 0,
                withSampleData = sampleData,
            )
            settings.completeOnboarding(currency)
            onDone()
        }
    }
}

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    vm: OnboardingViewModel = koinViewModel(),
    backupVm: BackupViewModel = koinViewModel(),
) {
    var showPicker by remember { mutableStateOf(false) }
    val pickBackup = rememberImportPicker(backupVm)
    BackupDialogs(backupVm, onRestored = onFinished)
    backupVm.message?.takeIf { backupVm.preview == null && backupVm.importUri == null }?.let { msg ->
        AlertDialog(
            onDismissRequest = { backupVm.message = null },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { backupVm.message = null }) { Text("OK") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("👛", style = MaterialTheme.typography.displayMedium)
        when (vm.step) {
            0 -> {
                Text("Welcome", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Track your money privately. Everything stays on this phone: no account, no cloud, " +
                        "and the app has no internet permission at all.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your currency", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "All amounts use one currency. You can change the symbol later, but amounts are not converted.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("${Currency.getInstance(vm.currency).getDisplayName(Locale.getDefault())} (${vm.currency})")
                        }
                    }
                }
                Button(onClick = { vm.step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
                // New phone: bring everything back from a backup file instead of starting over.
                TextButton(onClick = pickBackup, modifier = Modifier.fillMaxWidth()) { Text("Restore from a backup") }
            }

            else -> {
                Text("Your first account", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Where is your money? You can add more accounts later.", style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    value = vm.accountName,
                    onValueChange = { vm.accountName = it },
                    label = { Text("Account name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SelectorField(
                    label = "Type",
                    selectedText = "${vm.accountType.emoji}  ${vm.accountType.label}",
                    options = AccountType.entries,
                    optionText = { "${it.emoji}  ${it.label}" },
                    onSelect = { vm.accountType = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = vm.openingText,
                    onValueChange = { vm.openingText = it },
                    label = { Text("Current balance") },
                    prefix = { Text(Money.symbol(vm.currency) + " ") },
                    isError = !vm.openingValid,
                    supportingText = { if (!vm.openingValid) Text("Enter a valid amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = vm.sampleData, onCheckedChange = { vm.sampleData = it })
                    Column {
                        Text("Add sample data", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Fills the app with 3 months of example transactions so you can explore it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { vm.step = 0 }) { Text("Back") }
                    Button(
                        onClick = { vm.finish(onFinished) },
                        enabled = !vm.busy && vm.accountName.isNotBlank() && vm.openingValid,
                        modifier = Modifier.weight(1f),
                    ) { Text("Start tracking") }
                }
            }
        }
    }

    if (showPicker) {
        CurrencyPickerDialog(
            selected = vm.currency,
            onPick = {
                vm.currency = it
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}
