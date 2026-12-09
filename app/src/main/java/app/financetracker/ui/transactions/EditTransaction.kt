package app.financetracker.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.db.AccountEntity
import app.financetracker.data.db.CategoryEntity
import app.financetracker.data.db.TransactionEntity
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.CategoryKind
import app.financetracker.domain.Money
import app.financetracker.domain.TransactionType
import app.financetracker.domain.shortLabel
import app.financetracker.ui.categories.CategoryDialog
import app.financetracker.ui.design.ActionRow
import app.financetracker.ui.design.ActionStyle
import app.financetracker.ui.design.AlertAction
import app.financetracker.ui.design.AppAlert
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.AppTextField
import app.financetracker.ui.design.BarButton
import app.financetracker.ui.design.Chip
import app.financetracker.ui.design.DatePickerSheet
import app.financetracker.ui.design.FieldRow
import app.financetracker.ui.design.OptionSheet
import app.financetracker.ui.design.PickerRow
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.SectionLabel
import app.financetracker.ui.design.SegmentedControl
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EditTransactionViewModel(
    val id: Long,
    private val repo: LedgerRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val isNew = id == 0L

    var type by mutableStateOf(TransactionType.EXPENSE)
        private set
    var amountText by mutableStateOf("")
    var accountId by mutableStateOf<Long?>(null)
    var toAccountId by mutableStateOf<Long?>(null)
    var categoryId by mutableStateOf<Long?>(null)
    var date by mutableStateOf(LocalDate.now())
    var payee by mutableStateOf("")
    var note by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var currency by mutableStateOf("EUR")
        private set
    var payeeSuggestions by mutableStateOf<List<String>>(emptyList())
        private set

    private var allPayees: List<String> = emptyList()
    private var userPickedCategory = false
    private var saving = false
    private val kind = MutableStateFlow(CategoryKind.EXPENSE)

    val accounts: StateFlow<List<AccountEntity>> =
        repo.activeAccounts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<CategoryEntity>> =
        kind.flatMapLatest { repo.categories(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            currency = settings.currency.first()
            allPayees = repo.recentPayees()
            if (!isNew) {
                repo.getTransaction(id)?.let { tx ->
                    changeType(tx.type)
                    amountText = Money.toInputText(tx.amount, currency)
                    accountId = tx.accountId
                    toAccountId = tx.toAccountId
                    categoryId = tx.categoryId
                    userPickedCategory = true
                    date = LocalDate.ofEpochDay(tx.epochDay)
                    payee = tx.payee
                    note = tx.note
                }
            } else {
                accountId = accounts.first { it.isNotEmpty() }.first().id
            }
        }
    }

    fun changeType(t: TransactionType) {
        if (t == type) return
        type = t
        if (t != TransactionType.TRANSFER) {
            kind.value = if (t == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
            categoryId = null
            userPickedCategory = false
        }
    }

    fun pickCategory(id: Long) {
        categoryId = id
        userPickedCategory = true
    }

    /** Kind of category that fits the current transaction type. */
    val categoryKind: CategoryKind get() = kind.value

    /** Creates a category from the "+ New" chip and selects it straight away. */
    fun createCategory(category: CategoryEntity) {
        viewModelScope.launch { pickCategory(repo.saveCategory(category)) }
    }

    fun updatePayee(text: String) {
        payee = text
        payeeSuggestions = if (text.isBlank()) emptyList() else
            allPayees.filter { it.startsWith(text, ignoreCase = true) && !it.equals(text, ignoreCase = true) }.take(4)
    }

    /** Picking a known payee pre-selects the category used last time. */
    fun choosePayee(name: String) {
        payee = name
        payeeSuggestions = emptyList()
        if (!userPickedCategory && type != TransactionType.TRANSFER) {
            viewModelScope.launch {
                val last = repo.lastCategoryForPayee(name)
                if (last != null && categories.value.any { it.id == last }) categoryId = last
            }
        }
    }

    fun save(onDone: () -> Unit) {
        val amount = Money.parse(amountText, currency)
        val from = accountId
        error = when {
            amount == null || amount <= 0 -> "Enter an amount greater than zero"
            from == null -> "Choose an account"
            type == TransactionType.TRANSFER && toAccountId == null -> "Choose the account to transfer to"
            type == TransactionType.TRANSFER && toAccountId == from -> "Choose two different accounts"
            else -> null
        }
        if (error != null || saving) return
        saving = true
        viewModelScope.launch {
            repo.saveTransaction(
                TransactionEntity(
                    id = id,
                    type = type,
                    amount = amount!!,
                    epochDay = date.toEpochDay(),
                    accountId = from!!,
                    toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    payee = payee.trim(),
                    note = note.trim(),
                ),
            )
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.deleteTransaction(id)
            onDone()
        }
    }
}

private enum class AccountPick { FROM, TO }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTransactionScreen(
    id: Long,
    onDone: () -> Unit,
    vm: EditTransactionViewModel = koinViewModel(key = "edit-$id") { parametersOf(id) },
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var creatingCategory by remember { mutableStateOf(false) }
    var pickingAccount by remember { mutableStateOf<AccountPick?>(null) }
    val amountFocus = remember { FocusRequester() }
    val c = AppTheme.colors
    val accountLabel = { a: AccountEntity -> "${a.type.emoji}  ${a.name}" }

    LaunchedEffect(Unit) { if (vm.isNew) amountFocus.requestFocus() }

    AppScreen(
        title = if (vm.isNew) "New Transaction" else "Transaction",
        leading = if (vm.isNew) ({ BarButton("Cancel", onDone) }) else null,
        onBack = if (vm.isNew) null else onDone,
        actions = { BarButton("Save", { vm.save(onDone) }, prominent = true) },
    ) {
        item {
            val types = TransactionType.entries
            SegmentedControl(
                types.map { it.name.lowercase().replaceFirstChar { ch -> ch.uppercase() } },
                types.indexOf(vm.type),
                { vm.changeType(types[it]) },
            )
        }

        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Money.symbol(vm.currency), style = AppTheme.type.title1, color = c.secondaryLabel, modifier = Modifier.padding(end = 6.dp))
                    AppTextField(
                        value = vm.amountText,
                        onValueChange = { vm.amountText = it },
                        placeholder = "0",
                        textStyle = AppTheme.type.hero.copy(fontSize = AppTheme.type.hero.fontSize * 1.2f).tabular(),
                        textAlign = TextAlign.Center,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        // As wide as the number, so the symbol stays next to it and the pair stays centred.
                        modifier = Modifier.focusRequester(amountFocus).heightIn(min = 56.dp).width(IntrinsicSize.Max).widthIn(min = 36.dp),
                    )
                }
                vm.error?.let {
                    Text(it, style = AppTheme.type.footnote, color = c.expense, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        item {
            Column {
                Section {
                    PickerRow(
                        if (vm.type == TransactionType.TRANSFER) "From" else "Account",
                        accounts.firstOrNull { it.id == vm.accountId }?.let(accountLabel) ?: "Choose",
                        onClick = { pickingAccount = AccountPick.FROM },
                    )
                    if (vm.type == TransactionType.TRANSFER) {
                        PickerRow(
                            "To",
                            accounts.firstOrNull { it.id == vm.toAccountId }?.let(accountLabel) ?: "Choose",
                            onClick = { pickingAccount = AccountPick.TO },
                        )
                    }
                    PickerRow("Date", dateLabel(vm.date), onClick = { showDatePicker = true })
                }
                if (vm.type == TransactionType.TRANSFER && accounts.size < 2) {
                    Text(
                        "You need at least two accounts for a transfer. Add one under Settings → Accounts.",
                        style = AppTheme.type.footnote,
                        color = c.secondaryLabel,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }
            }
        }

        if (vm.type != TransactionType.TRANSFER) {
            item {
                Column {
                    SectionLabel("Category")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { cat ->
                            Chip(cat.name, vm.categoryId == cat.id, { vm.pickCategory(cat.id) }, leading = cat.emoji)
                        }
                        Chip("New", false, { creatingCategory = true }, leading = "+")
                    }
                }
            }
        }

        item {
            Section(footer = "Same names are added up in Reports.") {
                FieldRow {
                    AppTextField(
                        value = vm.payee,
                        onValueChange = vm::updatePayee,
                        placeholder = if (vm.type == TransactionType.INCOME) "Name, e.g. Salary" else "Name, e.g. Monster, Rent",
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (vm.payeeSuggestions.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        vm.payeeSuggestions.forEach { s -> Chip(s, false, { vm.choosePayee(s) }) }
                    }
                }
                FieldRow {
                    AppTextField(
                        value = vm.note,
                        onValueChange = { vm.note = it },
                        placeholder = "Note",
                        singleLine = false,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (!vm.isNew) {
            item { Section { ActionRow("Delete Transaction", { confirmDelete = true }, destructive = true) } }
        }
    }

    pickingAccount?.let { which ->
        val options = if (which == AccountPick.TO) accounts.filter { it.id != vm.accountId } else accounts
        OptionSheet(
            title = if (which == AccountPick.TO) "To Account" else "Account",
            options = options,
            selected = options.firstOrNull { it.id == (if (which == AccountPick.TO) vm.toAccountId else vm.accountId) },
            label = accountLabel,
            onSelect = {
                if (which == AccountPick.TO) vm.toAccountId = it.id else vm.accountId = it.id
                pickingAccount = null
            },
            onDismissRequest = { pickingAccount = null },
        )
    }

    if (creatingCategory) {
        CategoryDialog(
            initial = null,
            kind = vm.categoryKind,
            onDismiss = { creatingCategory = false },
            onSave = {
                vm.createCategory(it)
                creatingCategory = false
            },
        )
    }

    if (showDatePicker) {
        DatePickerSheet(
            selected = vm.date,
            onPick = {
                vm.date = it
                showDatePicker = false
            },
            onDismissRequest = { showDatePicker = false },
        )
    }

    if (confirmDelete) {
        AppAlert(
            title = "Delete this transaction?",
            message = "This can't be undone.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { confirmDelete = false },
                AlertAction("Delete", ActionStyle.Destructive) { vm.delete(onDone) },
            ),
        )
    }
}

private fun dateLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.shortLabel()
    }
}
