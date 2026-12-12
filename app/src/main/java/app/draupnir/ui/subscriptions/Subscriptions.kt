package app.draupnir.ui.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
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
import app.draupnir.domain.shortLabel
import app.draupnir.ui.components.EmojiBadge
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
import app.draupnir.ui.design.sensitive
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.tabular
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate

data class SubscriptionsState(
    val currency: String = "EUR",
    val subscriptions: List<SubscriptionDetails> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val loaded: Boolean = false,
) {
    /** What they all come to in an average month; paused ones cost nothing. */
    val perMonth: Long
        get() = subscriptions.filter { !it.accountArchived }.sumOf { it.subscription.interval.perMonth(it.subscription.amount) }
}

class SubscriptionsViewModel(private val repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<SubscriptionsState> =
        combine(settings.currency, repo.subscriptions(), repo.activeAccounts()) { c, s, a -> SubscriptionsState(c, s, a, loaded = true) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsState())

    fun save(subscription: SubscriptionEntity) = viewModelScope.launch { repo.saveSubscription(subscription) }
    fun stop(id: Long) = viewModelScope.launch { repo.cancelSubscription(id) }
}

@Composable
fun SubscriptionsScreen(onBack: () -> Unit, vm: SubscriptionsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SubscriptionEntity?>(null) }
    val c = AppTheme.colors

    AppScreen(title = "Subscriptions", onBack = onBack) {
        if (!state.loaded) return@AppScreen
        if (state.subscriptions.isNotEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Average per month", style = AppTheme.type.footnote, color = c.secondaryLabel)
                    Text(
                        Money.format(state.perMonth, state.currency),
                        style = AppTheme.type.title1.tabular(),
                        color = c.label,
                        modifier = Modifier.sensitive(radius = 12.dp),
                    )
                }
            }
        }
        item {
            Section(
                separatorInset = IconRowInset,
                footer = "Each charge is added to your transactions on its date. To add a subscription, record an expense " +
                    "in the Subscriptions category and choose how often it repeats.",
            ) {
                if (state.subscriptions.isEmpty()) EmptyMessage("No subscriptions yet.")
                state.subscriptions.forEach { item ->
                    val s = item.subscription
                    ListRow(
                        title = s.payee.ifBlank { item.categoryName ?: "Subscription" },
                        subtitle = if (item.accountArchived) "Paused: ${item.accountName} is archived"
                        else "${s.interval.label} · next ${LocalDate.ofEpochDay(s.nextDay).shortLabel()}",
                        leading = { EmojiBadge(item.categoryEmoji ?: "🔁", Color(item.categoryColor ?: 0xFF8E8E93)) },
                        trailing = {
                            Text(
                                Money.format(s.amount, state.currency),
                                style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = c.label,
                                modifier = Modifier.sensitive(),
                            )
                        },
                        onClick = { editing = s },
                    )
                }
            }
        }
    }

    editing?.let { s ->
        SubscriptionSheet(
            initial = s,
            accounts = state.accounts,
            currency = state.currency,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null },
            onStop = { vm.stop(s.id); editing = null },
        )
    }
}

/** Changes what future charges look like, or stops them. Past charges are never touched. */
@Composable
fun SubscriptionSheet(
    initial: SubscriptionEntity,
    accounts: List<AccountEntity>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (SubscriptionEntity) -> Unit,
    onStop: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    // Overdue only while paused: resuming must not add the charges it skipped.
    val initialNext = remember {
        initial.interval.firstAfter(LocalDate.ofEpochDay(initial.anchorDay), maxOf(LocalDate.ofEpochDay(initial.nextDay), today).minusDays(1))
    }
    var name by remember { mutableStateOf(initial.payee) }
    var amountText by remember { mutableStateOf(Money.toInputText(initial.amount, currency)) }
    var interval by remember { mutableStateOf(initial.interval) }
    var next by remember { mutableStateOf(initialNext) }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var pickInterval by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickAccount by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText, currency)
    val account = accounts.firstOrNull { it.id == accountId }

    FormSheet(
        title = "Subscription",
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = amount != null && amount > 0 && account != null,
        onConfirm = {
            val sameDates = interval == initial.interval && next == initialNext
            onSave(
                initial.copy(
                    payee = name.trim(),
                    amount = amount!!,
                    interval = interval,
                    accountId = accountId,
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
            PickerRow("Account", account?.let { "${it.type.emoji}  ${it.name}" } ?: "Choose", onClick = { pickAccount = true })
        }
        Section(footer = "Changes apply from the next charge on. Charges already made stay as they are.") {
            PickerRow("Repeats", interval.label, onClick = { pickInterval = true })
            PickerRow("Next charge", if (next == today) "Today" else next.shortLabel(), onClick = { pickDate = true })
        }
        Section { ActionRow("Stop Subscription", { confirmStop = true }, destructive = true) }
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
            // Past days would add old charges again.
            onPick = { next = maxOf(it, today); pickDate = false },
            onDismissRequest = { pickDate = false },
        )
    }
    if (pickAccount) {
        OptionSheet(
            title = "Account",
            options = accounts,
            selected = account,
            label = { "${it.type.emoji}  ${it.name}" },
            onSelect = { accountId = it.id; pickAccount = false },
            onDismissRequest = { pickAccount = false },
        )
    }
    if (confirmStop) {
        AppAlert(
            title = "Stop ${if (initial.payee.isBlank()) "this subscription" else "“${initial.payee}”"}?",
            message = "No more charges will be added here. Past charges stay in your transactions. Remember to cancel it " +
                "with the provider too.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { confirmStop = false },
                AlertAction("Stop", ActionStyle.Destructive) { confirmStop = false; onStop() },
            ),
        )
    }
}
