package app.financetracker.ui.transactions

import app.financetracker.ui.design.sensitive
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.PeriodTotals
import app.financetracker.data.db.TransactionDetails
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.Money
import app.financetracker.domain.TransactionType
import app.financetracker.domain.dayHeader
import app.financetracker.domain.dayRange
import app.financetracker.ui.components.MonthSwitcher
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.components.TransactionRow
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.EmptyMessage
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.SearchField
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.Stat
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.YearMonth

data class DayGroup(val date: LocalDate, val items: List<TransactionDetails>) {
    /** Income minus expenses for the day; transfers don't change the total. */
    val net: Long = items.sumOf {
        when (it.tx.type) {
            TransactionType.INCOME -> it.tx.amount
            TransactionType.EXPENSE -> -it.tx.amount
            TransactionType.TRANSFER -> 0L
        }
    }
}

data class TransactionsState(
    val currency: String = "EUR",
    val month: YearMonth = YearMonth.now(),
    val query: String = "",
    val totals: PeriodTotals = PeriodTotals(),
    val days: List<DayGroup> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())
    private val query = MutableStateFlow("")

    private val items = combine(month, query) { m, q -> m to q }
        .flatMapLatest { (m, q) -> repo.transactions(m.dayRange(), q) }
    private val totals = month.flatMapLatest { repo.totals(it.dayRange()) }

    val state: StateFlow<TransactionsState> = combine(settings.currency, month, query, totals, items) { c, m, q, t, list ->
        TransactionsState(
            currency = c,
            month = m,
            query = q,
            totals = t,
            days = list.groupBy { it.tx.epochDay }.map { (day, txs) -> DayGroup(LocalDate.ofEpochDay(day), txs) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsState())

    fun setMonth(m: YearMonth) { month.value = m }
    fun setQuery(q: String) { query.value = q }
}

@Composable
fun TransactionsScreen(
    onOpenTransaction: (Long) -> Unit,
    vm: TransactionsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = AppTheme.colors

    AppScreen(title = "Activity", largeTitle = true, spacing = 16.dp) {
        item { SearchField(state.query, vm::setQuery, "Search name, note or category") }
        item { MonthSwitcher(state.month, vm::setMonth) }
        item {
            StatRow {
                Stat("Income", Money.format(state.totals.income, state.currency), c.income, Modifier.weight(1f))
                Stat("Spent", Money.formatSigned(-state.totals.expense, state.currency), c.expense, Modifier.weight(1f))
                Stat(
                    "Net",
                    Money.formatSigned(state.totals.net, state.currency),
                    if (state.totals.net >= 0) c.income else c.expense,
                    Modifier.weight(1f),
                )
            }
        }
        if (state.days.isEmpty()) {
            item { EmptyMessage(if (state.query.isBlank()) "No transactions this month." else "Nothing matches “${state.query}”.") }
        }
        items(state.days, key = { it.date.toEpochDay() }) { group ->
            Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.date.dayHeader(), style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.weight(1f))
                    Text(Money.formatSigned(group.net, state.currency), style = AppTheme.type.footnote.tabular(), color = c.secondaryLabel, modifier = Modifier.sensitive())
                }
                Section(separatorInset = IconRowInset) {
                    group.items.forEach { item -> TransactionRow(item, state.currency) { onOpenTransaction(item.tx.id) } }
                }
            }
        }
    }
}
