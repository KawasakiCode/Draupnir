package app.financetracker.ui.reports

import app.financetracker.ui.design.sensitive
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.db.NameSpend
import app.financetracker.data.db.TransactionDetails
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.Money
import app.financetracker.domain.Period
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.PeriodSwitcher
import app.financetracker.ui.components.TransactionRow
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.EmptyMessage
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.NumericText
import app.financetracker.ui.design.ProgressBar
import app.financetracker.ui.design.Section
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.math.roundToInt

/** Sentinel category id for "no category", used in routes and queries. */
const val UNCATEGORISED = -1L

internal fun share(part: Long, whole: Long): Float = if (whole <= 0) 0f else part.toFloat() / whole

/** "41%", or one decimal below 1% so a small but real share doesn't read as "0%". */
internal fun percent(part: Long, whole: Long): String {
    val p = share(part, whole) * 100
    return when {
        part <= 0 -> "0%"
        p < 1f -> "${(p * 10).roundToInt().coerceAtLeast(1) / 10.0}%"
        else -> "${p.roundToInt()}%"
    }
}

internal fun displayName(name: String) = name.ifBlank { "(no name)" }

// ---------------------------------------------------------------------------------------------
// Category detail: what a category is made of, by name.
// ---------------------------------------------------------------------------------------------

data class CategoryDetailState(
    val currency: String = "EUR",
    val period: Period = Period(),
    val name: String = "",
    val emoji: String = "❓",
    val color: Long = 0xFF9E9E9E,
    val allExpenses: Long = 0,
    val names: List<NameSpend> = emptyList(),
    val transactions: List<TransactionDetails> = emptyList(),
) {
    val total: Long get() = names.sumOf { it.total }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailViewModel(
    val categoryId: Long,
    initialPeriod: Period,
    repo: LedgerRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val period = MutableStateFlow(initialPeriod)
    private val category = if (categoryId == UNCATEGORISED) flowOf(null) else repo.category(categoryId)
    private val names = period.flatMapLatest { repo.nameSpend(it.range) }
    private val transactions = period.flatMapLatest { repo.transactionsInCategory(categoryId, it.range) }
    private val totals = period.flatMapLatest { repo.totals(it.range) }

    val state: StateFlow<CategoryDetailState> = combine(
        combine(settings.currency, period, category) { c, p, cat -> Triple(c, p, cat) },
        names,
        transactions,
        totals,
    ) { (currency, p, cat), allNames, txs, t ->
        val wanted = if (categoryId == UNCATEGORISED) null else categoryId
        CategoryDetailState(
            currency = currency,
            period = p,
            name = cat?.name ?: "Uncategorised",
            emoji = cat?.emoji ?: "❓",
            color = cat?.color ?: 0xFF9E9E9E,
            allExpenses = t.expense,
            names = allNames.filter { it.categoryId == wanted },
            transactions = txs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryDetailState())

    fun setPeriod(p: Period) { period.value = p }
}

@Composable
fun CategoryDetailScreen(
    categoryId: Long,
    initialPeriod: Period,
    onBack: () -> Unit,
    onOpenName: (name: String, categoryId: Long, period: Period) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    vm: CategoryDetailViewModel = koinViewModel(key = "category-$categoryId") { parametersOf(categoryId, initialPeriod) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency
    val color = Color(state.color)
    val c = AppTheme.colors

    AppScreen(title = state.name, onBack = onBack) {
        item { PeriodSwitcher(state.period, vm::setPeriod) }
        item {
            SummaryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge(state.emoji, color, size = 36)
                    Text("Spent on ${state.name}", style = AppTheme.type.subheadline, color = c.secondaryLabel, modifier = Modifier.padding(start = 12.dp))
                }
                NumericText(Money.format(state.total, currency), AppTheme.type.title1.tabular(), c.label, Modifier.sensitive(radius = 12.dp))
                ShareBar("of all spending (${Money.format(state.allExpenses, currency)})", state.total, state.allExpenses, color)
            }
        }
        item {
            Section(header = "By name") {
                if (state.names.isEmpty()) EmptyMessage("Nothing spent here in this period.")
                state.names.forEach { n ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenName(n.name, vm.categoryId, state.period) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(displayName(n.name), style = AppTheme.type.body, color = c.label)
                                Text(
                                    "${n.count}× · ${percent(n.total, state.total)} of ${state.name}",
                                    style = AppTheme.type.footnote,
                                    color = c.secondaryLabel,
                                )
                            }
                            Text(Money.format(n.total, currency), style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(), color = c.label, modifier = Modifier.sensitive())
                        }
                        ProgressBar(share(n.total, state.total), color, height = 4.dp)
                    }
                }
            }
        }
        if (state.transactions.isNotEmpty()) {
            item {
                Section(header = "Transactions", separatorInset = IconRowInset) {
                    state.transactions.forEach { t -> TransactionRow(t, currency) { onOpenTransaction(t.tx.id) } }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Name detail: everything about one name, e.g. "Monster" in Beverages.
// ---------------------------------------------------------------------------------------------

data class NameDetailState(
    val currency: String = "EUR",
    val period: Period = Period(),
    val categoryName: String = "Uncategorised",
    val emoji: String = "❓",
    val color: Long = 0xFF9E9E9E,
    val categoryTotal: Long = 0,
    val allExpenses: Long = 0,
    val transactions: List<TransactionDetails> = emptyList(),
) {
    val total: Long get() = transactions.sumOf { it.tx.amount }
    val count: Int get() = transactions.size
    val average: Long get() = if (count == 0) 0 else total / count
}

@OptIn(ExperimentalCoroutinesApi::class)
class NameDetailViewModel(
    val name: String,
    val categoryId: Long,
    initialPeriod: Period,
    repo: LedgerRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val period = MutableStateFlow(initialPeriod)
    private val category = if (categoryId == UNCATEGORISED) flowOf(null) else repo.category(categoryId)
    private val transactions = period.flatMapLatest { repo.transactionsWithName(name, categoryId, it.range) }
    private val categorySpend = period.flatMapLatest { repo.categorySpend(it.range) }
    private val totals = period.flatMapLatest { repo.totals(it.range) }

    val state: StateFlow<NameDetailState> = combine(
        combine(settings.currency, period, category) { c, p, cat -> Triple(c, p, cat) },
        transactions,
        categorySpend,
        totals,
    ) { (currency, p, cat), txs, spend, t ->
        val wanted = if (categoryId == UNCATEGORISED) null else categoryId
        NameDetailState(
            currency = currency,
            period = p,
            categoryName = cat?.name ?: "Uncategorised",
            emoji = cat?.emoji ?: "❓",
            color = cat?.color ?: 0xFF9E9E9E,
            categoryTotal = spend.firstOrNull { it.categoryId == wanted }?.total ?: 0,
            allExpenses = t.expense,
            transactions = txs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NameDetailState())

    fun setPeriod(p: Period) { period.value = p }
}

@Composable
fun NameDetailScreen(
    name: String,
    categoryId: Long,
    initialPeriod: Period,
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    vm: NameDetailViewModel = koinViewModel(key = "name-$categoryId-$name") { parametersOf(name, categoryId, initialPeriod) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency
    val color = Color(state.color)
    val c = AppTheme.colors

    AppScreen(title = displayName(name), onBack = onBack) {
        item { PeriodSwitcher(state.period, vm::setPeriod) }
        item {
            SummaryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge(state.emoji, color, size = 36)
                    Text(
                        "${displayName(name)} in ${state.categoryName}",
                        style = AppTheme.type.subheadline,
                        color = c.secondaryLabel,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                NumericText(Money.format(state.total, currency), AppTheme.type.title1.tabular(), c.label, Modifier.sensitive(radius = 12.dp))
                Text(
                    if (state.count == 0) "No purchases in this period"
                    else "${state.count} purchase${if (state.count == 1) "" else "s"} · average ${Money.format(state.average, currency)}",
                    style = AppTheme.type.subheadline,
                    color = c.secondaryLabel,
                    modifier = Modifier.sensitive(),
                )
                ShareBar("of ${state.categoryName} (${Money.format(state.categoryTotal, currency)})", state.total, state.categoryTotal, color)
                ShareBar("of all spending (${Money.format(state.allExpenses, currency)})", state.total, state.allExpenses, c.accent)
            }
        }
        if (state.transactions.isNotEmpty()) {
            item {
                Section(header = "Transactions", separatorInset = IconRowInset) {
                    state.transactions.forEach { t -> TransactionRow(t, currency) { onOpenTransaction(t.tx.id) } }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun SummaryCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(AppShapes.card).background(AppTheme.colors.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** "41% of Beverages (€60.00)" with a bar underneath. */
@Composable
private fun ShareBar(label: String, part: Long, whole: Long, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(percent(part, whole), style = AppTheme.type.title3.tabular(), color = AppTheme.colors.label)
            Text(label, style = AppTheme.type.subheadline, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(start = 8.dp, bottom = 1.dp).sensitive())
        }
        ProgressBar(share(part, whole), color)
    }
}
