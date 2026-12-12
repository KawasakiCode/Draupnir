package app.draupnir.ui.repeating

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.draupnir.data.LedgerRepository
import app.draupnir.data.db.AccountEntity
import app.draupnir.data.db.SubscriptionDetails
import app.draupnir.data.db.SubscriptionEntity
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.domain.Money
import app.draupnir.domain.SubscriptionInterval
import app.draupnir.domain.TransactionType
import app.draupnir.domain.shortLabel
import app.draupnir.ui.components.EmojiBadge
import app.draupnir.ui.components.StatRow
import app.draupnir.ui.components.netColor
import app.draupnir.ui.components.signedAmountColor
import app.draupnir.ui.components.signedAmountText
import app.draupnir.ui.design.ActionRow
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.DatePickerSheet
import app.draupnir.ui.design.EmptyMessage
import app.draupnir.ui.design.FieldRow
import app.draupnir.ui.design.FormSheet
import app.draupnir.ui.design.IconRowInset
import app.draupnir.ui.design.ListRow
import app.draupnir.ui.design.OptionSheet
import app.draupnir.ui.design.PickerRow
import app.draupnir.ui.design.Section
import app.draupnir.ui.design.SectionLabel
import app.draupnir.ui.design.Stat
import app.draupnir.ui.design.sensitive
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.tabular
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate

/** How one repeat is called: "Next charge", "Next payment", "Next transfer". */
val TransactionType.repeatNoun: String
    get() = when (this) {
        TransactionType.EXPENSE -> "charge"
        TransactionType.INCOME -> "payment"
        TransactionType.TRANSFER -> "transfer"
    }

private val TransactionType.sheetTitle: String
    get() = when (this) {
        TransactionType.EXPENSE -> "Subscription"
        TransactionType.INCOME -> "Repeating Income"
        TransactionType.TRANSFER -> "Repeating Transfer"
    }

private val TransactionType.sectionTitle: String
    get() = when (this) {
        TransactionType.EXPENSE -> "Subscriptions"
        TransactionType.INCOME -> "Income"
        TransactionType.TRANSFER -> "Transfers"
    }

data class RepeatingState(
    val currency: String = "EUR",
    val items: List<SubscriptionDetails> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val loaded: Boolean = false,
) {
    /** What all of one type come to in an average month; paused ones do not count. */
    fun perMonth(type: TransactionType): Long =
        items.filter { it.subscription.type == type && it.archivedAccountName == null }
            .sumOf { it.subscription.interval.perMonth(it.subscription.amount) }
}

class RepeatingViewModel(private val repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<RepeatingState> =
        combine(settings.currency, repo.subscriptions(), repo.activeAccounts()) { c, r, a -> RepeatingState(c, r, a, loaded = true) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RepeatingState())

    fun save(subscription: SubscriptionEntity) = viewModelScope.launch { repo.saveSubscription(subscription) }
    fun stop(id: Long) = viewModelScope.launch { repo.cancelSubscription(id) }
}

@Composable
fun RepeatingScreen(onBack: () -> Unit, vm: RepeatingViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SubscriptionEntity?>(null) }
    val c = AppTheme.colors

    AppScreen(title = "Repeating", onBack = onBack) {
        if (!state.loaded) return@AppScreen
        if (state.items.isEmpty()) {
            item { Section { EmptyMessage("Nothing repeats yet.") } }
        } else {
            item {
                val income = state.perMonth(TransactionType.INCOME)
                val spent = state.perMonth(TransactionType.EXPENSE)
                Column {
                    SectionLabel("Average per month")
                    StatRow {
                        Stat("Income", Money.format(income, state.currency), c.income, Modifier.weight(1f))
                        Stat("Spent", Money.formatSigned(-spent, state.currency), c.label, Modifier.weight(1f))
                        Stat(
                            "Net",
                            Money.formatSigned(income - spent, state.currency),
                            netColor(income - spent),
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        TransactionType.entries.forEach { type ->
            val ofType = state.items.filter { it.subscription.type == type }
            if (ofType.isNotEmpty()) {
                item(key = type) {
                    Section(header = type.sectionTitle, separatorInset = IconRowInset) {
                        ofType.forEach { RepeatingRow(it, state.currency) { editing = it.subscription } }
                    }
                }
            }
        }
        item {
            Text(
                "Each one is added to your transactions on its date. To add one, record a transaction in the " +
                    "Subscriptions or Salary category, or a transfer, and choose how often it repeats. Other " +
                    "categories can be made repeating under Settings → Categories.",
                style = AppTheme.type.footnote,
                color = c.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    editing?.let { s ->
        RepeatingSheet(
            initial = s,
            accounts = state.accounts,
            currency = state.currency,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null },
            onStop = { vm.stop(s.id); editing = null },
        )
    }
}

@Composable
private fun RepeatingRow(item: SubscriptionDetails, currency: String, onClick: () -> Unit) {
    val s = item.subscription
    val c = AppTheme.colors
    val transfer = s.type == TransactionType.TRANSFER
    ListRow(
        title = s.payee.ifBlank { if (transfer) "${item.accountName} → ${item.toAccountName ?: "?"}" else item.categoryName ?: "No name" },
        subtitle = item.archivedAccountName?.let { "Paused: $it is archived" }
            ?: "${s.interval.label} · next ${LocalDate.ofEpochDay(s.nextDay).shortLabel()}",
        leading = {
            if (transfer) EmojiBadge("🔄", c.secondaryLabel)
            else EmojiBadge(item.categoryEmoji ?: "🔁", Color(item.categoryColor ?: 0xFF8E8E93))
        },
        trailing = {
            Text(
                signedAmountText(s.amount, s.type, currency),
                style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(),
                color = signedAmountColor(s.type),
                modifier = Modifier.sensitive(),
            )
        },
        onClick = onClick,
    )
}

/** Changes what future repeats look like, or stops them. Past transactions are never touched. */
@Composable
fun RepeatingSheet(
    initial: SubscriptionEntity,
    accounts: List<AccountEntity>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (SubscriptionEntity) -> Unit,
    onStop: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val noun = initial.type.repeatNoun
    val transfer = initial.type == TransactionType.TRANSFER
    // Overdue only while paused: resuming must not add what it skipped.
    val initialNext = remember {
        initial.interval.firstAfter(LocalDate.ofEpochDay(initial.anchorDay), maxOf(LocalDate.ofEpochDay(initial.nextDay), today).minusDays(1))
    }
    var name by remember { mutableStateOf(initial.payee) }
    var amountText by remember { mutableStateOf(Money.toInputText(initial.amount, currency)) }
    var interval by remember { mutableStateOf(initial.interval) }
    var next by remember { mutableStateOf(initialNext) }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var toAccountId by remember { mutableStateOf(initial.toAccountId) }
    var pickInterval by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickAccount by remember { mutableStateOf(false) }
    var pickToAccount by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText, currency)
    val account = accounts.firstOrNull { it.id == accountId }
    val toAccount = accounts.firstOrNull { it.id == toAccountId }
    val accountsValid = account != null && (!transfer || (toAccount != null && toAccount != account))
    val accountLabel = { a: AccountEntity -> "${a.type.emoji}  ${a.name}" }

    FormSheet(
        title = initial.type.sheetTitle,
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = amount != null && amount > 0 && accountsValid,
        onConfirm = {
            val sameDates = interval == initial.interval && next == initialNext
            onSave(
                initial.copy(
                    payee = name.trim(),
                    amount = amount!!,
                    interval = interval,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    // A new rhythm is counted from the date chosen here.
                    anchorDay = if (sameDates) initial.anchorDay else next.toEpochDay(),
                    nextDay = next.toEpochDay(),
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
            FieldRow(label = "Amount") {
                AppTextField(
                    amountText,
                    { amountText = it },
                    "${Money.symbol(currency)} 0",
                    textAlign = TextAlign.End,
                    textStyle = AppTheme.type.body.tabular(),
                    isError = amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PickerRow(if (transfer) "From" else "Account", account?.let(accountLabel) ?: "Choose", onClick = { pickAccount = true })
            if (transfer) PickerRow("To", toAccount?.let(accountLabel) ?: "Choose", onClick = { pickToAccount = true })
        }
        Section(footer = "Changes apply from the next $noun on. Past ${noun}s stay as they are.") {
            PickerRow("Repeats", interval.label, onClick = { pickInterval = true })
            PickerRow("Next $noun", if (next == today) "Today" else next.shortLabel(), onClick = { pickDate = true })
        }
        Section { ActionRow(if (initial.type == TransactionType.EXPENSE) "Stop Subscription" else "Stop Repeating", { confirmStop = true }, destructive = true) }
    }

    if (pickInterval) {
        OptionSheet(
            title = "Repeats",
            options = SubscriptionInterval.entries,
            selected = interval,
            label = { it.label },
            onSelect = { interval = it; pickInterval = false },
            onDismissRequest = { pickInterval = false },
        )
    }
    if (pickDate) {
        DatePickerSheet(
            selected = next,
            // Past days would add old ones again.
            onPick = { next = maxOf(it, today); pickDate = false },
            onDismissRequest = { pickDate = false },
        )
    }
    if (pickAccount) {
        OptionSheet(
            title = "Account",
            options = accounts,
            selected = account,
            label = accountLabel,
            onSelect = { accountId = it.id; pickAccount = false },
            onDismissRequest = { pickAccount = false },
        )
    }
    if (pickToAccount) {
        OptionSheet(
            title = "To Account",
            options = accounts.filter { it.id != accountId },
            selected = toAccount,
            label = accountLabel,
            onSelect = { toAccountId = it.id; pickToAccount = false },
            onDismissRequest = { pickToAccount = false },
        )
    }
    if (confirmStop) {
        AppAlert(
            title = "Stop ${if (initial.payee.isBlank()) "repeating this $noun" else "“${initial.payee}”"}?",
            message = "No more ${noun}s will be added. Past ${noun}s stay in your transactions." +
                if (initial.type == TransactionType.EXPENSE) " Remember to cancel it with the provider too." else "",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { confirmStop = false },
                AlertAction("Stop", ActionStyle.Destructive) { confirmStop = false; onStop() },
            ),
        )
    }
}
