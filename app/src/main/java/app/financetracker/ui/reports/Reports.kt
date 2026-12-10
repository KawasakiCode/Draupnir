package app.financetracker.ui.reports

import app.financetracker.ui.design.Sensitivity
import app.financetracker.ui.design.sensitive
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.financetracker.data.db.NameSpend
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.DayRange
import app.financetracker.domain.Money
import app.financetracker.domain.Period
import app.financetracker.domain.PeriodKind
import app.financetracker.domain.TransactionType
import app.financetracker.domain.shortLabel
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.PeriodSwitcher
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.EmptyMessage
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.NumericText
import app.financetracker.ui.design.ProgressBar
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.SectionTitle
import app.financetracker.ui.design.SegmentedControl
import app.financetracker.ui.design.Stat
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import app.financetracker.ui.theme.tabular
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

data class MonthBar(val month: YearMonth, val income: Long, val expense: Long)

enum class GroupBy(val label: String) { CATEGORY("Category"), NAME("Name") }

data class ReportsState(
    val currency: String = "EUR",
    val period: Period = Period(),
    val totals: PeriodTotals = PeriodTotals(),
    val spending: List<CategorySpend> = emptyList(),
    val names: List<NameSpend> = emptyList(),
    val groupBy: GroupBy = GroupBy.CATEGORY,
    val trend: List<MonthBar> = emptyList(),
) {
    val totalSpent: Long get() = spending.sumOf { it.total }

    /** Category totals by id (null = uncategorised), to show a name's share of its category. */
    val categoryTotals: Map<Long?, Long> get() = spending.associate { it.categoryId to it.total }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val period = MutableStateFlow(Period())

    /**
     * Monthly income and expenses for the trend chart: the selected month and the five before
     * it, the twelve months of the selected year, or the last twelve months for all time.
     */
    private val trend = period.flatMapLatest { p ->
        val (first, count) = when (p.kind) {
            PeriodKind.MONTH -> p.anchor.minusMonths(5) to 6
            PeriodKind.YEAR -> YearMonth.of(p.anchor.year, 1) to 12
            PeriodKind.ALL -> YearMonth.now().minusMonths(11) to 12
        }
        val last = first.plusMonths(count - 1L)
        repo.dailyTotals(DayRange(first.atDay(1).toEpochDay(), last.atEndOfMonth().toEpochDay())).map { days ->
            val byMonth = days.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) }
            (0 until count).map { i ->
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

    private val groupBy = MutableStateFlow(GroupBy.CATEGORY)

    val state: StateFlow<ReportsState> = combine(
        combine(settings.currency, period, groupBy) { c, p, g -> Triple(c, p, g) },
        period.flatMapLatest { repo.totals(it.range) },
        period.flatMapLatest { repo.categorySpend(it.range) },
        period.flatMapLatest { repo.nameSpend(it.range) },
        trend,
    ) { (c, p, g), t, s, n, tr -> ReportsState(c, p, t, s, n, g, tr) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsState())

    fun setPeriod(p: Period) { period.value = p }
    fun setGroupBy(g: GroupBy) { groupBy.value = g }
}

@Composable
fun ReportsScreen(
    onOpenCategory: (categoryId: Long, period: Period) -> Unit,
    onOpenName: (name: String, categoryId: Long, period: Period) -> Unit,
    vm: ReportsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency
    val c = AppTheme.colors
    // Charts draw themselves in whenever the period changes.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(state.period) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, Motion.smooth())
    }

    AppScreen(title = "Reports", largeTitle = true) {
        item { PeriodSwitcher(state.period, vm::setPeriod) }
        item {
            StatRow {
                Stat("Income", Money.format(state.totals.income, currency), c.income, Modifier.weight(1f))
                Stat("Spent", Money.formatSigned(-state.totals.expense, currency), c.expense, Modifier.weight(1f))
                val rate = if (state.totals.income > 0) (state.totals.net * 100 / state.totals.income).toInt() else 0
                Stat(
                    "Saved",
                    if (state.totals.income > 0) "$rate%" else "–",
                    if (rate >= 0) c.income else c.expense,
                    Modifier.weight(1f),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Spending")
                val groups = GroupBy.entries
                SegmentedControl(groups.map { "By ${it.label.lowercase()}" }, groups.indexOf(state.groupBy), { vm.setGroupBy(groups[it]) })
            }
        }
        if (state.spending.isEmpty()) {
            item { Section { EmptyMessage("No expenses in this period.") } }
        } else if (state.groupBy == GroupBy.CATEGORY) {
            item {
                Box(
                    Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Donut(state.spending, reveal.value, Modifier.size(210.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Spent", style = AppTheme.type.footnote, color = c.secondaryLabel)
                        NumericText(Money.format(state.totalSpent, currency), AppTheme.type.title2.tabular(), c.label, Modifier.sensitive(Sensitivity.TOTAL, radius = 12.dp))
                    }
                }
            }
            item {
                Section(separatorInset = IconRowInset) {
                    state.spending.forEach { s ->
                        CategoryLegendRow(s, state.totalSpent, currency) { onOpenCategory(s.categoryId ?: UNCATEGORISED, state.period) }
                    }
                }
            }
        } else {
            item {
                Section(separatorInset = IconRowInset, footer = "Same names are added up. Tap one to see its share of its category.") {
                    state.names.forEach { n ->
                        NameRow(n, state.categoryTotals[n.categoryId] ?: 0, state.totalSpent, currency) {
                            onOpenName(n.name, n.categoryId ?: UNCATEGORISED, state.period)
                        }
                    }
                }
            }
        }
        item {
            val trendTitle = when (state.period.kind) {
                PeriodKind.MONTH -> "Last 6 months"
                PeriodKind.YEAR -> "${state.period.anchor.year}"
                PeriodKind.ALL -> "Last 12 months"
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Income and spending")
                Column(Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(18.dp)) {
                    Text(trendTitle, style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 12.dp))
                    TrendBars(state.trend, reveal.value, Modifier.fillMaxWidth().height(170.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        state.trend.forEach {
                            Text(
                                it.month.shortLabel(),
                                style = AppTheme.type.caption2,
                                color = c.secondaryLabel,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        LegendDot(c.income, "Income")
                        LegendDot(c.expense, "Spending")
                    }
                }
            }
        }
    }
}

@Composable
private fun Donut(slices: List<CategorySpend>, reveal: Float, modifier: Modifier) {
    val total = slices.sumOf { it.total }.toFloat().coerceAtLeast(1f)
    val track = AppTheme.colors.fill
    Canvas(modifier) {
        val stroke = 26.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        var start = -90f
        // Flat ends with a hairline gap between slices, as in Apple's charts.
        val gap = if (slices.size > 1) 1.6f else 0f
        slices.forEach { s ->
            val sweep = s.total / total * 360f * reveal
            val drawn = sweep - gap
            if (drawn > 0.1f) {
                drawArc(
                    color = Color(s.color ?: 0xFF8E8E93),
                    startAngle = start + gap / 2,
                    sweepAngle = drawn,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt),
                )
            }
            start += sweep
        }
    }
}

/** One name in the "By name" list: total, count, share of its category and of all spending. */
@Composable
private fun NameRow(n: NameSpend, categoryTotal: Long, allTotal: Long, currency: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    val color = Color(n.color ?: 0xFF8E8E93)
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(n.emoji ?: "❓", color, size = 32)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(displayName(n.name), style = AppTheme.type.body, color = c.label)
                Text(
                    "${n.count}× · ${percent(n.total, categoryTotal)} of ${n.categoryName ?: "Uncategorised"}",
                    style = AppTheme.type.footnote,
                    color = c.secondaryLabel,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(n.total, currency), style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(), color = c.label, modifier = Modifier.sensitive())
                Text("${percent(n.total, allTotal)} of all", style = AppTheme.type.footnote, color = c.secondaryLabel)
            }
        }
        Box(Modifier.padding(start = 46.dp)) { ProgressBar(share(n.total, allTotal), color, height = 4.dp) }
    }
}

@Composable
private fun CategoryLegendRow(s: CategorySpend, total: Long, currency: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    val color = Color(s.color ?: 0xFF8E8E93)
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(s.emoji ?: "❓", color, size = 32)
            Text(s.name ?: "Uncategorised", style = AppTheme.type.body, color = c.label, modifier = Modifier.padding(start = 14.dp).weight(1f))
            Text(percent(s.total, total), style = AppTheme.type.subheadline.tabular(), color = c.secondaryLabel, modifier = Modifier.padding(end = 10.dp))
            Text(Money.format(s.total, currency), style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(), color = c.label, modifier = Modifier.sensitive())
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.padding(start = 2.dp).size(22.dp))
        }
        Box(Modifier.padding(start = 46.dp)) { ProgressBar(share(s.total, total), color, height = 4.dp) }
    }
}

@Composable
private fun TrendBars(bars: List<MonthBar>, reveal: Float, modifier: Modifier) {
    val incomeC = AppTheme.colors.income
    val expenseC = AppTheme.colors.expense
    val grid = AppTheme.colors.separator
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val max = bars.maxOf { maxOf(it.income, it.expense) }.toFloat().coerceAtLeast(1f)
        val slot = size.width / bars.size
        val barW = (slot * 0.26f).coerceAtMost(14.dp.toPx())
        val radius = CornerRadius(barW / 2)
        for (i in 0..3) {
            val y = size.height * i / 3f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        }
        bars.forEachIndexed { i, b ->
            val cx = slot * i + slot / 2
            val hi = b.income / max * size.height * reveal
            val he = b.expense / max * size.height * reveal
            if (hi > 0) drawRoundRect(incomeC, Offset(cx - barW - 1.5.dp.toPx(), size.height - hi), Size(barW, hi), radius)
            if (he > 0) drawRoundRect(expenseC, Offset(cx + 1.5.dp.toPx(), size.height - he), Size(barW, he), radius)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(start = 6.dp))
    }
}
