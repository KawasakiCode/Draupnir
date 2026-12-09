package app.financetracker.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.PeriodSwitcher
import app.financetracker.ui.components.TransactionRow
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

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${state.emoji}  ${state.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { PeriodSwitcher(state.period, vm::setPeriod, Modifier.padding(top = 4.dp)) }
            item {
                SummaryCard {
                    Text("Spent on ${state.name}", style = MaterialTheme.typography.labelLarge)
                    Text(Money.format(state.total, currency), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    ShareBar(
                        label = "of all spending (${Money.format(state.allExpenses, currency)})",
                        part = state.total,
                        whole = state.allExpenses,
                        color = color,
                    )
                }
            }
            item { SectionTitle("By name") }
            if (state.names.isEmpty()) item { EmptyState("Nothing spent here in this period.") }
            items(state.names, key = { "n-" + it.name.lowercase() }) { n ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenName(n.name, vm.categoryId, state.period) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(n.name), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${n.count}× · ${percent(n.total, state.total)} of ${state.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(Money.format(n.total, currency), fontWeight = FontWeight.SemiBold)
                    }
                    Bar(share(n.total, state.total), color)
                }
            }
            if (state.transactions.isNotEmpty()) item { SectionTitle("Transactions") }
            items(state.transactions, key = { "t-" + it.tx.id }) { t ->
                TransactionRow(t, currency) { onOpenTransaction(t.tx.id) }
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

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(displayName(name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { PeriodSwitcher(state.period, vm::setPeriod, Modifier.padding(top = 4.dp)) }
            item {
                SummaryCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EmojiBadge(state.emoji, color, size = 36)
                        Text(
                            "${displayName(name)} in ${state.categoryName}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Text(Money.format(state.total, currency), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.count == 0) "No purchases in this period"
                        else "${state.count} purchase${if (state.count == 1) "" else "s"} · average ${Money.format(state.average, currency)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ShareBar(
                        label = "of ${state.categoryName} (${Money.format(state.categoryTotal, currency)})",
                        part = state.total,
                        whole = state.categoryTotal,
                        color = color,
                    )
                    ShareBar(
                        label = "of all spending (${Money.format(state.allExpenses, currency)})",
                        part = state.total,
                        whole = state.allExpenses,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (state.transactions.isNotEmpty()) item { SectionTitle("Transactions") }
            items(state.transactions, key = { it.tx.id }) { t ->
                TransactionRow(t, currency) { onOpenTransaction(t.tx.id) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun SummaryCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

/** "41% of Beverages (€60.00)" with a bar underneath. */
@Composable
private fun ShareBar(label: String, part: Long, whole: Long, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(percent(part, whole), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp))
        }
        Bar(share(part, whole), color)
    }
}

@Composable
internal fun Bar(fraction: Float, color: Color) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = color,
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().height(6.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
