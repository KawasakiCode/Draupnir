package app.draupnir.ui.transactions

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
import app.draupnir.data.LedgerRepository
import app.draupnir.data.db.AccountEntity
import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.db.SubscriptionEntity
import app.draupnir.data.db.TransactionEntity
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.Money
import app.draupnir.domain.SubscriptionInterval
import app.draupnir.domain.TransactionType
import app.draupnir.domain.firstAutomatic
import app.draupnir.domain.shortLabel
import app.draupnir.ui.categories.CategoryDialog
import app.draupnir.ui.design.ActionRow
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.BarButton
import app.draupnir.ui.design.Chip
import app.draupnir.ui.design.DatePickerSheet
import app.draupnir.ui.design.FieldRow
import app.draupnir.ui.design.LocalOverlays
import app.draupnir.ui.design.OptionSheet
import app.draupnir.ui.design.PickerRow
import app.draupnir.ui.design.Section
import app.draupnir.ui.design.SectionLabel
import app.draupnir.ui.design.SegmentedControl
import app.draupnir.ui.repeating.RepeatingSheet
import app.draupnir.ui.repeating.repeatNoun
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.tabular
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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

    private var pickedRepeat by mutableStateOf<SubscriptionInterval?>(null)
    private var userPickedRepeat by mutableStateOf(false)

    /**
     * How often this repeats; null means just this once. Starts at monthly in a repeating
     * category, whose transactions usually do, but not for transfers, which usually do not.
     */
    val repeat: SubscriptionInterval?
        get() = when {
            userPickedRepeat -> pickedRepeat
            isNew && type != TransactionType.TRANSFER -> SubscriptionInterval.MONTHLY
            else -> null
        }

    fun pickRepeat(interval: SubscriptionInterval?) {
        pickedRepeat = interval
        userPickedRepeat = true
    }

    /** Set when an edited repeat needs an answer: this one only, or future ones too? */
    var askScope by mutableStateOf(false)

    private var original: TransactionEntity? = null
    private val subscriptionId = MutableStateFlow<Long?>(null)

    /** The repeating entry this transaction came from, if any. */
    val subscription: StateFlow<SubscriptionEntity?> = subscriptionId
        .flatMapLatest { if (it == null) flowOf(null) else repo.subscription(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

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
                    original = tx
                    subscriptionId.value = tx.subscriptionId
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
        userPickedRepeat = false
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

    /** Whether "Repeats" is offered: a transfer or a repeating category, not repeating already. */
    fun canRepeat(linked: SubscriptionEntity?, categories: List<CategoryEntity>): Boolean =
        linked == null && (type == TransactionType.TRANSFER || categories.any { it.id == categoryId && it.subscription })

    /**
     * Saves and calls [onDone] with a message worth showing, if any. [future] says whether an
     * edited repeat also changes the ones to come; when that is not known yet,
     * [askScope] is set instead and nothing is saved.
     */
    fun save(future: Boolean? = null, onDone: (String?) -> Unit) {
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
            val old = original
            // Read again rather than trusted: the subscription may have been stopped meanwhile.
            // Changing the type (say, expense to income) makes it a transaction of its own.
            val linked = old?.subscriptionId?.let { repo.subscription(it).first() }?.takeIf { it.type == type }
            val tx = (old ?: TransactionEntity(type = type, amount = amount!!, epochDay = 0, accountId = from!!)).copy(
                type = type,
                amount = amount!!,
                epochDay = date.toEpochDay(),
                accountId = from!!,
                toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                payee = payee.trim(),
                note = note.trim(),
                subscriptionId = linked?.id,
            )
            val interval = repeat?.takeIf { canRepeat(linked, categories.value) }
            // Only what was edited moves to future ones: an old charge may have an old price.
            val updated = if (linked == null) null else linked.copy(
                amount = if (tx.amount != old.amount) tx.amount else linked.amount,
                accountId = if (tx.accountId != old.accountId) tx.accountId else linked.accountId,
                toAccountId = if (tx.toAccountId != old.toAccountId) tx.toAccountId else linked.toAccountId,
                categoryId = if (tx.categoryId != old.categoryId) tx.categoryId else linked.categoryId,
                payee = if (tx.payee != old.payee) tx.payee else linked.payee,
                note = if (tx.note != old.note) tx.note else linked.note,
            )
            when {
                interval != null -> {
                    val next = repo.startSubscription(tx, interval)
                    onDone("Repeats ${interval.label.lowercase()}. Next ${tx.type.repeatNoun}: ${next.shortLabel()}")
                }
                updated != null && updated != linked && future == null -> {
                    saving = false
                    askScope = true
                }
                updated != null && future == true -> {
                    repo.saveChargeAndSubscription(tx, updated)
                    onDone(null)
                }
                else -> {
                    repo.saveTransaction(tx)
                    onDone(null)
                }
            }
        }
    }

    fun saveSubscription(subscription: SubscriptionEntity) = viewModelScope.launch { repo.saveSubscription(subscription) }

    fun stopSubscription(id: Long) = viewModelScope.launch { repo.cancelSubscription(id) }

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
    var pickingRepeat by remember { mutableStateOf(false) }
    var editingSubscription by remember { mutableStateOf(false) }
    val subscription by vm.subscription.collectAsStateWithLifecycle()
    val overlays = LocalOverlays.current
    val saved: (String?) -> Unit = { message ->
        message?.let(overlays::toast)
        onDone()
    }
    val amountFocus = remember { FocusRequester() }
    val c = AppTheme.colors
    val accountLabel = { a: AccountEntity -> "${a.type.emoji}  ${a.name}" }

    LaunchedEffect(Unit) { if (vm.isNew) amountFocus.requestFocus() }

    AppScreen(
        title = if (vm.isNew) "New Transaction" else "Transaction",
        leading = if (vm.isNew) ({ BarButton("Cancel", onDone) }) else null,
        onBack = if (vm.isNew) null else onDone,
        actions = { BarButton("Save", { vm.save(onDone = saved) }, prominent = true) },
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

        val linked = subscription?.takeIf { it.type == vm.type }
        if (linked != null) {
            item {
                Section(footer = "Next ${linked.type.repeatNoun}: ${LocalDate.ofEpochDay(linked.nextDay).shortLabel()}, added automatically.") {
                    PickerRow("Repeats", linked.interval.label, onClick = { editingSubscription = true })
                }
            }
        } else if (vm.canRepeat(linked, categories)) {
            item {
                Section(footer = repeatFooter(vm.repeat, vm.type.repeatNoun, vm.date, vm.isNew)) {
                    PickerRow("Repeats", vm.repeat?.label ?: "Never", onClick = { pickingRepeat = true })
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

    if (pickingRepeat) {
        OptionSheet(
            title = "Repeats",
            options = listOf(null) + SubscriptionInterval.entries,
            selected = vm.repeat,
            label = { it?.label ?: "Never" },
            onSelect = {
                vm.pickRepeat(it)
                pickingRepeat = false
            },
            onDismissRequest = { pickingRepeat = false },
        )
    }

    subscription?.takeIf { editingSubscription }?.let { s ->
        RepeatingSheet(
            initial = s,
            accounts = accounts,
            currency = vm.currency,
            onDismiss = { editingSubscription = false },
            onSave = {
                vm.saveSubscription(it)
                editingSubscription = false
            },
            onStop = {
                vm.stopSubscription(s.id)
                editingSubscription = false
            },
        )
    }

    if (vm.askScope) {
        val noun = vm.type.repeatNoun
        AppAlert(
            title = "Change future ${noun}s too?",
            message = "This $noun repeats.",
            actions = listOf(
                AlertAction("This and Future Ones", ActionStyle.Primary) {
                    vm.askScope = false
                    vm.save(future = true, onDone = saved)
                },
                AlertAction("Only This One") {
                    vm.askScope = false
                    vm.save(future = false, onDone = saved)
                },
                AlertAction("Cancel", ActionStyle.Cancel) { vm.askScope = false },
            ),
        )
    }

    if (confirmDelete) {
        AppAlert(
            title = "Delete this transaction?",
            message = if (subscription != null) "Only this one is deleted. It keeps repeating; to stop that, tap Repeats above."
            else "This can't be undone.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { confirmDelete = false },
                AlertAction("Delete", ActionStyle.Destructive) { vm.delete(onDone) },
            ),
        )
    }
}

/** Says what saving will do: when the next one is, or that there is none. */
private fun repeatFooter(repeat: SubscriptionInterval?, noun: String, date: LocalDate, isNew: Boolean): String {
    if (repeat == null) return "Recorded once."
    val today = LocalDate.now()
    if (isNew && date.isAfter(today)) return "First $noun: ${date.shortLabel()}, added automatically."
    return "Next $noun: ${dateLabel(repeat.firstAutomatic(date, today))}, added automatically."
}

private fun dateLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.shortLabel()
    }
}
