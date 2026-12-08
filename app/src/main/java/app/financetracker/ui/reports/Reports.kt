package app.financetracker.ui.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.LedgerRepository
import app.financetracker.data.PeriodTotals
import app.financetracker.data.db.CategorySpend
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.DayRange
import app.financetracker.domain.Money
import app.financetracker.domain.TransactionType
import app.financetracker.domain.dayRange
import app.financetracker.domain.shortLabel
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.MonthSwitcher
import app.financetracker.ui.components.SectionCard
import app.financetracker.ui.components.StatColumn
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.theme.expenseColor
import app.financetracker.ui.theme.incomeColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

data class MonthBar(val month: YearMonth, val income: Long, val expense: Long)

data class ReportsState(
    val currency: String = "EUR",
    val month: YearMonth = YearMonth.now(),
    val totals: PeriodTotals = PeriodTotals(),
    val spending: List<CategorySpend> = emptyList(),
    val trend: List<MonthBar> = emptyList(),
) {
    val totalSpent: Long get() = spending.sumOf { it.total }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    /** Income and expenses for the selected month and the five before it. */
    private val trend = month.flatMapLatest { m ->
        val first = m.minusMonths(5)
        repo.dailyTotals(DayRange(first.atDay(1).toEpochDay(), m.atEndOfMonth().toEpochDay())).map { days ->
            val byMonth = days.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) }
            (0..5).map { i ->
                val ym = first.plusMonths(i.toLong())
                val list = byMonth[ym].orEmpty()
                MonthBar(
                    ym,
                    income = list.filter { it.type == TransactionType.INCOME }.sumOf { it.total },
                    expense = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.total },
                )
            }
        }
    }

    val state: StateFlow<ReportsState> = combine(
        settings.currency,
        month,
        month.flatMapLatest { repo.totals(it.dayRange()) },
        month.flatMapLatest { repo.categorySpend(it.dayRange()) },
        trend,
    ) { c, m, t, s, tr -> ReportsState(c, m, t, s, tr) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsState())

    fun setMonth(m: YearMonth) { month.value = m }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(vm: ReportsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency

    Scaffold(topBar = { TopAppBar(title = { Text("Reports") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { MonthSwitcher(state.month, vm::setMonth) }
            item {
                SectionCard(title = "Summary") {
                    StatRow {
                        StatColumn("Income", Money.format(state.totals.income, currency), incomeColor, Modifier.weight(1f))
                        StatColumn("Expenses", Money.format(state.totals.expense, currency), expenseColor, Modifier.weight(1f))
                        val rate = if (state.totals.income > 0) (state.totals.net * 100 / state.totals.income).toInt() else 0
                        StatColumn(
                            "Saved",
                            if (state.totals.income > 0) "$rate%" else "–",
                            if (rate >= 0) incomeColor else expenseColor,
                            Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                SectionCard(title = "Spending by category") {
                    if (state.spending.isEmpty()) {
                        EmptyState("No expenses this month.")
                    } else {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Donut(state.spending, Modifier.size(200.dp))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Spent", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        Money.format(state.totalSpent, currency),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            state.spending.forEach { s -> CategoryLegendRow(s, state.totalSpent, currency) }
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Income vs expenses, 6 months") {
                    Column(Modifier.padding(16.dp)) {
                        TrendBars(state.trend, Modifier.fillMaxWidth().height(160.dp))
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            state.trend.forEach {
                                Text(
                                    it.month.shortLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            LegendDot(incomeColor, "Income")
                            LegendDot(expenseColor, "Expenses")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Donut(slices: List<CategorySpend>, modifier: Modifier) {
    val total = slices.sumOf { it.total }.toFloat().coerceAtLeast(1f)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier) {
        val stroke = 28.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        var start = -90f
        val gap = if (slices.size > 1) 1.5f else 0f
        slices.forEach { s ->
            val sweep = s.total / total * 360f
            drawArc(
                color = Color(s.color ?: 0xFF9E9E9E),
                startAngle = start + gap / 2,
                sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            start += sweep
        }
    }
}

@Composable
private fun CategoryLegendRow(s: CategorySpend, total: Long, currency: String) {
    val fraction = if (total > 0) s.total.toFloat() / total else 0f
    val color = Color(s.color ?: 0xFF9E9E9E)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(s.emoji ?: "❓", color, size = 30)
            Text(s.name ?: "Uncategorised", modifier = Modifier.padding(start = 10.dp).weight(1f))
            Text("${(fraction * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp))
            Text(Money.format(s.total, currency), fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = color,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp).height(4.dp),
        )
    }
}

@Composable
private fun TrendBars(bars: List<MonthBar>, modifier: Modifier) {
    val incomeC = incomeColor
    val expenseC = expenseColor
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val max = bars.maxOf { maxOf(it.income, it.expense) }.toFloat().coerceAtLeast(1f)
        val slot = size.width / bars.size
        val barW = (slot * 0.28f).coerceAtMost(18.dp.toPx())
        val radius = CornerRadius(4.dp.toPx())
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        bars.forEachIndexed { i, b ->
            val cx = slot * i + slot / 2
            val hi = b.income / max * size.height
            val he = b.expense / max * size.height
            drawRoundRect(incomeC, Offset(cx - barW - 2.dp.toPx(), size.height - hi), Size(barW, hi), radius)
            drawRoundRect(expenseC, Offset(cx + 2.dp.toPx(), size.height - he), Size(barW, he), radius)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
    }
}
