package app.financetracker.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.financetracker.ui.components.SelectorField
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
import java.time.ZoneOffset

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val amountFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { if (vm.isNew) amountFocus.requestFocus() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "New transaction" else "Edit transaction") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (!vm.isNew) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete") }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val types = TransactionType.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                types.forEachIndexed { index, t ->
                    SegmentedButton(
                        selected = vm.type == t,
                        onClick = { vm.changeType(t) },
                        shape = SegmentedButtonDefaults.itemShape(index, types.size),
                    ) {
                        Text(t.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }

            OutlinedTextField(
                value = vm.amountText,
                onValueChange = { vm.amountText = it },
                label = { Text("Amount") },
                prefix = { Text(Money.symbol(vm.currency) + " ") },
                textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
            )

            SelectorField(
                label = if (vm.type == TransactionType.TRANSFER) "From account" else "Account",
                selectedText = accounts.firstOrNull { it.id == vm.accountId }?.let { "${it.type.emoji}  ${it.name}" } ?: "",
                options = accounts,
                optionText = { "${it.type.emoji}  ${it.name}" },
                onSelect = { vm.accountId = it.id },
                modifier = Modifier.fillMaxWidth(),
            )

            if (vm.type == TransactionType.TRANSFER) {
                SelectorField(
                    label = "To account",
                    selectedText = accounts.firstOrNull { it.id == vm.toAccountId }?.let { "${it.type.emoji}  ${it.name}" } ?: "",
                    options = accounts.filter { it.id != vm.accountId },
                    optionText = { "${it.type.emoji}  ${it.name}" },
                    onSelect = { vm.toAccountId = it.id },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (accounts.size < 2) {
                    Text(
                        "You need at least two accounts for a transfer. Add one under Settings → Accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text("Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = vm.categoryId == c.id,
                            onClick = { vm.pickCategory(c.id) },
                            label = { Text("${c.emoji} ${c.name}", fontSize = 14.sp) },
                        )
                    }
                    AssistChip(
                        onClick = { creatingCategory = true },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        label = { Text("New", fontSize = 14.sp) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(vm.date.shortLabel())
                }
                val today = LocalDate.now()
                if (vm.date != today) AssistChip(onClick = { vm.date = today }, label = { Text("Today") })
                if (vm.date != today.minusDays(1)) AssistChip(onClick = { vm.date = today.minusDays(1) }, label = { Text("Yesterday") })
            }

            OutlinedTextField(
                value = vm.payee,
                onValueChange = vm::updatePayee,
                label = { Text("Name") },
                placeholder = { Text(if (vm.type == TransactionType.INCOME) "e.g. Salary" else "e.g. Monster, Rent") },
                supportingText = { Text("Same names are added up in Reports") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            if (vm.payeeSuggestions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.payeeSuggestions.forEach { s -> AssistChip(onClick = { vm.choosePayee(s) }, label = { Text(s) }) }
                }
            }

            OutlinedTextField(
                value = vm.note,
                onValueChange = { vm.note = it },
                label = { Text("Note (optional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = { vm.save(onDone) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (vm.isNew) "Save" else "Save changes")
            }
        }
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
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = vm.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { vm.date = LocalDate.ofEpochDay(it / 86_400_000L) }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete transaction?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { vm.delete(onDone) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
