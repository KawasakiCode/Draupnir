package app.financetracker.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.db.AccountEntity
import app.financetracker.data.db.AccountWithBalance
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.AccountType
import app.financetracker.domain.Money
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.SelectorField
import app.financetracker.ui.theme.expenseColor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

data class AccountsState(val currency: String = "EUR", val accounts: List<AccountWithBalance> = emptyList())

class AccountsViewModel(private val repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<AccountsState> = combine(settings.currency, repo.accountsWithBalance()) { c, a -> AccountsState(c, a) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsState())

    fun save(account: AccountEntity) = viewModelScope.launch { repo.saveAccount(account) }
    fun archive(account: AccountEntity) = viewModelScope.launch { repo.saveAccount(account.copy(archived = true)) }
    fun delete(account: AccountEntity) = viewModelScope.launch { repo.deleteAccount(account.id) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(onBack: () -> Unit, vm: AccountsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "Add account") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Net worth", style = MaterialTheme.typography.labelLarge)
                        Text(
                            Money.format(state.accounts.filter { it.account.includeInNetWorth }.sumOf { it.balance }, state.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (state.accounts.isEmpty()) item { EmptyState("No accounts yet.") }
            items(state.accounts, key = { it.account.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth().clickable { editing = item.account }) {
                    ListItem(
                        leadingContent = { EmojiBadge(item.account.type.emoji, MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(item.account.name) },
                        supportingContent = {
                            Text(item.account.type.label + if (!item.account.includeInNetWorth) " · not in net worth" else "")
                        },
                        trailingContent = {
                            Text(
                                Money.format(item.balance, state.currency),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.balance < 0) expenseColor else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        AccountDialog(
            initial = editing,
            currency = state.currency,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.save(it); creating = false; editing = null },
            onArchive = { vm.archive(it); editing = null },
            onDelete = { vm.delete(it); editing = null },
        )
    }
}

@Composable
private fun AccountDialog(
    initial: AccountEntity?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit,
    onArchive: (AccountEntity) -> Unit,
    onDelete: (AccountEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.CHECKING) }
    var openingText by remember { mutableStateOf(initial?.let { Money.toInputText(it.openingBalance, currency) } ?: "") }
    var negative by remember { mutableStateOf((initial?.openingBalance ?: 0) < 0) }
    var inNetWorth by remember { mutableStateOf(initial?.includeInNetWorth ?: true) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parsed = if (openingText.isBlank()) 0L else Money.parse(openingText.removePrefix("-"), currency)
    val valid = name.isNotBlank() && parsed != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New account" else "Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                SelectorField(
                    label = "Type",
                    selectedText = "${type.emoji}  ${type.label}",
                    options = AccountType.entries,
                    optionText = { "${it.emoji}  ${it.label}" },
                    onSelect = { type = it },
                )
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = it },
                    label = { Text("Opening balance") },
                    prefix = { Text(Money.symbol(currency) + " ") },
                    isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = negative, onCheckedChange = { negative = it })
                    Text("Balance is negative (money owed)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = inNetWorth, onCheckedChange = { inNetWorth = it })
                    Text("Include in net worth")
                }
                if (initial != null) {
                    Row {
                        TextButton(onClick = { onArchive(initial) }) { Text("Archive") }
                        TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val opening = (parsed ?: 0L).let { if (negative) -it else it }
                    onSave(
                        (initial ?: AccountEntity(name = "", type = type, currencyCode = currency)).copy(
                            name = name.trim(),
                            type = type,
                            openingBalance = opening,
                            includeInNetWorth = inNetWorth,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${initial.name}”?") },
            text = { Text("All transactions in this account will be deleted too. Archive it instead to keep its history.") },
            confirmButton = { TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
