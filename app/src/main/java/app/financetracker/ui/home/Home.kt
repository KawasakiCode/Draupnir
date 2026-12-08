package app.financetracker.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.BudgetProgress
import app.financetracker.data.LedgerRepository
import app.financetracker.data.PeriodTotals
import app.financetracker.data.db.AccountWithBalance
import app.financetracker.data.db.TransactionDetails
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.Money
import app.financetracker.domain.dayRange
import app.financetracker.domain.label
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.SectionCard
import app.financetracker.ui.components.StatColumn
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.components.TransactionRow
import app.financetracker.ui.theme.expenseColor
import app.financetracker.ui.theme.incomeColor
import app.financetracker.ui.theme.warningColor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.YearMonth

data class HomeState(
    val currency: String = "EUR",
    val accounts: List<AccountWithBalance> = emptyList(),
    val month: YearMonth = YearMonth.now(),
    val totals: PeriodTotals = PeriodTotals(),
    val budgets: List<BudgetProgress> = emptyList(),
    val recent: List<TransactionDetails> = emptyList(),
) {
    val netWorth: Long get() = accounts.filter { it.account.includeInNetWorth }.sumOf { it.balance }
}

class HomeViewModel(repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val month = YearMonth.now()

    val state: StateFlow<HomeState> = combine(
        settings.currency,
        repo.accountsWithBalance(),
        repo.totals(month.dayRange()),
        repo.budgetProgress(month),
        repo.recentTransactions(5),
    ) { currency, accounts, totals, budgets, recent ->
        HomeState(
            currency = currency,
            accounts = accounts,
            month = month,
            totals = totals,
            budgets = budgets.sortedByDescending { it.fraction }.take(3),
            recent = recent,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddTransaction: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenBudgets: () -> Unit,
    vm: HomeViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Finance Tracker") },
                actions = {
                    // Visible privacy promise: the app is offline by design.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Offline", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTransaction,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAccounts),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Net worth", style = MaterialTheme.typography.labelLarge)
                        Text(
                            Money.format(state.netWorth, currency),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${state.accounts.size} account${if (state.accounts.size == 1) "" else "s"} · Tap to manage",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            item {
                SectionCard(title = state.month.label(), actionLabel = "Details", onAction = onOpenTransactions) {
                    StatRow {
                        StatColumn("Income", Money.format(state.totals.income, currency), incomeColor, Modifier.weight(1f))
                        StatColumn("Expenses", Money.format(state.totals.expense, currency), expenseColor, Modifier.weight(1f))
                        StatColumn(
                            "Net",
                            Money.formatSigned(state.totals.net, currency),
                            if (state.totals.net >= 0) incomeColor else expenseColor,
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                SectionCard(title = "Budgets", actionLabel = "All budgets", onAction = onOpenBudgets) {
                    if (state.budgets.isEmpty()) {
                        EmptyState("No budgets yet. Set monthly limits in the Budgets tab.")
                    } else {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            state.budgets.forEach { BudgetMiniRow(it, currency) }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Recent transactions", actionLabel = "See all", onAction = onOpenTransactions) {
                    if (state.recent.isEmpty()) {
                        EmptyState("No transactions yet. Tap Add to record your first one.")
                    } else {
                        Column(Modifier.padding(bottom = 8.dp)) {
                            state.recent.forEach { item ->
                                TransactionRow(item, currency) { onOpenTransaction(item.tx.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetMiniRow(b: BudgetProgress, currency: String) {
    val color = when {
        b.fraction >= 1f -> expenseColor
        b.fraction >= 0.8f -> warningColor
        else -> MaterialTheme.colorScheme.primary
    }
    val daysLeft = YearMonth.now().atEndOfMonth().dayOfMonth - LocalDate.now().dayOfMonth
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(b.emoji, androidx.compose.ui.graphics.Color(b.color), size = 28)
            Text(b.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 10.dp).weight(1f))
            Text(
                "${Money.format(b.spent, currency)} / ${Money.format(b.limit, currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { b.fraction.coerceIn(0f, 1f) },
            color = color,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        if (b.fraction >= 1f) {
            Text("Over by ${Money.format(-b.remaining, currency)}", style = MaterialTheme.typography.labelSmall, color = expenseColor)
        } else {
            Text(
                "${Money.format(b.remaining, currency)} left · $daysLeft days to go",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
