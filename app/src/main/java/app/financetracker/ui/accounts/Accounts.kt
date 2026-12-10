package app.financetracker.ui.accounts

import app.financetracker.ui.design.Sensitivity
import app.financetracker.ui.design.sensitive
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import app.financetracker.ui.design.ActionRow
import app.financetracker.ui.design.ActionStyle
import app.financetracker.ui.design.AlertAction
import app.financetracker.ui.design.AppAlert
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.AppTextField
import app.financetracker.ui.design.EmptyMessage
import app.financetracker.ui.design.FieldRow
import app.financetracker.ui.design.FormSheet
import app.financetracker.ui.design.GlassIconButton
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.ListRow
import app.financetracker.ui.design.OptionSheet
import app.financetracker.ui.design.PickerRow
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.ToggleRow
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular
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

@Composable
fun AccountsScreen(onBack: () -> Unit, vm: AccountsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    val c = AppTheme.colors

    AppScreen(
        title = "Accounts",
        onBack = onBack,
        actions = { GlassIconButton(Icons.Rounded.Add, "Add account", { creating = true }) },
    ) {
        item {
            Column(
                Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Net worth", style = AppTheme.type.footnote, color = c.secondaryLabel)
                Text(
                    Money.format(state.accounts.filter { it.account.includeInNetWorth }.sumOf { it.balance }, state.currency),
                    style = AppTheme.type.title1.tabular(),
                    color = c.label,
                    modifier = Modifier.sensitive(Sensitivity.TOTAL, radius = 12.dp),
                )
            }
        }
        item {
            Section(separatorInset = IconRowInset, footer = "Tap an account to edit, archive or delete it.") {
                if (state.accounts.isEmpty()) EmptyMessage("No accounts yet.")
                state.accounts.forEach { item ->
                    ListRow(
                        title = item.account.name,
                        subtitle = item.account.type.label + if (!item.account.includeInNetWorth) " · not in net worth" else "",
                        leading = { EmojiBadge(item.account.type.emoji, c.accent) },
                        trailing = {
                            Text(
                                Money.format(item.balance, state.currency),
                                style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = if (item.balance < 0) c.expense else c.label,
                                modifier = Modifier.sensitive(),
                            )
                        },
                        onClick = { editing = item.account },
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        AccountSheet(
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
private fun AccountSheet(
    initial: AccountEntity?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit,
    onArchive: (AccountEntity) -> Unit,
    onDelete: (AccountEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.CHECKING) }
    var openingText by remember { mutableStateOf(initial?.let { Money.toInputText(kotlin.math.abs(it.openingBalance), currency) } ?: "") }
    var negative by remember { mutableStateOf((initial?.openingBalance ?: 0) < 0) }
    var inNetWorth by remember { mutableStateOf(initial?.includeInNetWorth ?: true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickType by remember { mutableStateOf(false) }
    val parsed = if (openingText.isBlank()) 0L else Money.parse(openingText.removePrefix("-"), currency)
    val valid = name.isNotBlank() && parsed != null

    FormSheet(
        title = if (initial == null) "New Account" else "Edit Account",
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = valid,
        onConfirm = {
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
    ) {
        Section {
            FieldRow {
                AppTextField(
                    name,
                    { name = it },
                    "Name",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PickerRow("Type", "${type.emoji}  ${type.label}", onClick = { pickType = true })
            FieldRow(label = "Opening balance") {
                AppTextField(
                    openingText,
                    { openingText = it },
                    "${Money.symbol(currency)} 0",
                    textAlign = TextAlign.End,
                    textStyle = AppTheme.type.body.tabular(),
                    isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Section(footer = "Turn on for loans and credit cards, where the balance is money you owe.") {
            ToggleRow("Balance is owed", negative, { negative = it })
            ToggleRow("Include in net worth", inNetWorth, { inNetWorth = it })
        }
        if (initial != null) {
            Section(footer = "Archiving hides the account but keeps its history.") {
                ActionRow("Archive Account", { onArchive(initial) })
                ActionRow("Delete Account", { confirmDelete = true }, destructive = true)
            }
        }
    }

    if (pickType) {
        OptionSheet(
            title = "Account Type",
            options = AccountType.entries,
            selected = type,
            label = { "${it.emoji}  ${it.label}" },
            onSelect = { type = it; pickType = false },
            onDismissRequest = { pickType = false },
        )
    }

    if (confirmDelete && initial != null) {
        AppAlert(
            title = "Delete “${initial.name}”?",
            message = "All transactions in this account will be deleted too. Archive it instead to keep its history.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { confirmDelete = false },
                AlertAction("Delete", ActionStyle.Destructive) { onDelete(initial) },
            ),
        )
    }
}
