package app.financetracker.ui.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.MonthSwitcher
import app.financetracker.ui.components.StatColumn
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.components.TransactionRow
import app.financetracker.ui.theme.expenseColor
import app.financetracker.ui.theme.incomeColor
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    onAddTransaction: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    vm: TransactionsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transactions") },
                actions = {
                    IconButton(onClick = {
                        if (searching) vm.setQuery("")
                        searching = !searching
                    }) {
                        Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, contentDescription = "Search")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTransaction) { Icon(Icons.Filled.Add, contentDescription = "Add transaction") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (searching) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text("Search payee, note or category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            MonthSwitcher(state.month, vm::setMonth)
            StatRow {
                StatColumn("Income", Money.format(state.totals.income, state.currency), incomeColor, Modifier.weight(1f))
                StatColumn("Expenses", Money.format(state.totals.expense, state.currency), expenseColor, Modifier.weight(1f))
                StatColumn(
                    "Net",
                    Money.formatSigned(state.totals.net, state.currency),
                    if (state.totals.net >= 0) incomeColor else expenseColor,
                    Modifier.weight(1f),
                )
            }
            HorizontalDivider()
            if (state.days.isEmpty()) {
                EmptyState(if (state.query.isBlank()) "No transactions this month." else "Nothing matches “${state.query}”.")
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    state.days.forEach { group ->
                        item(key = "h${group.date}") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    group.date.dayHeader(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    Money.formatSigned(group.net, state.currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(group.items, key = { it.tx.id }) { item ->
                            TransactionRow(item, state.currency) { onOpenTransaction(item.tx.id) }
                        }
                    }
                }
            }
        }
    }
}
