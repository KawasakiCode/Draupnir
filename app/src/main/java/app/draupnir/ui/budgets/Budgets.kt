package app.draupnir.ui.budgets

import app.draupnir.ui.design.sensitive
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.draupnir.data.BudgetProgress
import app.draupnir.data.LedgerRepository
import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.domain.BudgetLevel
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.Money
import app.draupnir.ui.components.BudgetBar
import app.draupnir.ui.components.EmojiBadge
import app.draupnir.ui.components.MonthSwitcher
import app.draupnir.ui.design.ActionRow
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.EmptyMessage
import app.draupnir.ui.design.FieldRow
import app.draupnir.ui.design.FormSheet
import app.draupnir.ui.design.GlassIconButton
import app.draupnir.ui.design.OptionSheet
import app.draupnir.ui.design.PickerRow
import app.draupnir.ui.design.Section
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.tabular
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.YearMonth

data class BudgetsState(
    val currency: String = "EUR",
    val month: YearMonth = YearMonth.now(),
    val budgets: List<BudgetProgress> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val budgetWarning: Int = BudgetLevel.DEFAULT_WARNING,
) {
    val totalLimit: Long get() = budgets.sumOf { it.limit }
    val totalSpent: Long get() = budgets.sumOf { it.spent }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(private val repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<BudgetsState> = combine(
        settings.settings,
        month,
        month.flatMapLatest { repo.budgetProgress(it) },
        repo.categories(CategoryKind.EXPENSE),
    ) { s, m, b, cats -> BudgetsState(s.currencyCode, m, b, cats, s.budgetWarning) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsState())

    fun setMonth(m: YearMonth) { month.value = m }
    fun save(categoryId: Long, amount: Long) = viewModelScope.launch { repo.saveBudget(categoryId, amount) }
    fun delete(budgetId: Long) = viewModelScope.launch { repo.deleteBudget(budgetId) }
}

@Composable
fun BudgetsScreen(vm: BudgetsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<BudgetProgress?>(null) }
    var creating by remember { mutableStateOf(false) }
    val c = AppTheme.colors

    AppScreen(
        title = "Budgets",
        largeTitle = true,
        actions = { GlassIconButton(Icons.Rounded.Add, "Add budget", { creating = true }) },
    ) {
        item { MonthSwitcher(state.month, vm::setMonth) }
        if (state.budgets.isNotEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(AppShapes.card).background(c.surface).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Spent of budgeted", style = AppTheme.type.footnote, color = c.secondaryLabel)
                    Text(
                        "${Money.format(state.totalSpent, state.currency)} of ${Money.format(state.totalLimit, state.currency)}",
                        style = AppTheme.type.title2.tabular(),
                        color = c.label,
                        modifier = Modifier.sensitive(radius = 12.dp),
                    )
                    BudgetBar(state.totalSpent, state.totalLimit, state.budgetWarning, height = 8.dp)
                    if (state.month == YearMonth.now() && state.totalLimit > state.totalSpent) {
                        val daysLeft = (state.month.atEndOfMonth().dayOfMonth - LocalDate.now().dayOfMonth + 1).coerceAtLeast(1)
                        Text(
                            "Safe to spend: ${Money.format((state.totalLimit - state.totalSpent) / daysLeft, state.currency)} a day",
                            style = AppTheme.type.subheadline,
                            color = c.secondaryLabel,
                            modifier = Modifier.sensitive(),
                        )
                    } else if (state.totalSpent > state.totalLimit) {
                        Text(
                            "Over by ${Money.format(state.totalSpent - state.totalLimit, state.currency)}",
                            style = AppTheme.type.subheadline,
                            color = c.expense,
                            modifier = Modifier.sensitive(),
                        )
                    }
                }
            }
        }
        item {
            Section {
                if (state.budgets.isEmpty()) EmptyMessage("No budgets yet. Tap + to set a monthly limit for a category.")
                state.budgets.forEach { b ->
                    Column(
                        Modifier.fillMaxWidth().clickable { editing = b }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmojiBadge(b.emoji, Color(b.color), size = 36)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(b.name, style = AppTheme.type.body, color = c.label)
                                Text(
                                    if (b.remaining >= 0) "${Money.format(b.remaining, state.currency)} left"
                                    else "Over by ${Money.format(-b.remaining, state.currency)}",
                                    style = AppTheme.type.footnote,
                                    color = if (b.remaining >= 0) c.secondaryLabel else c.expense,
                                    modifier = Modifier.sensitive(),
                                )
                            }
                            Text(
                                "${Money.format(b.spent, state.currency)} / ${Money.format(b.limit, state.currency)}",
                                style = AppTheme.type.subheadline.tabular(),
                                color = c.secondaryLabel,
                                modifier = Modifier.sensitive(),
                            )
                        }
                        BudgetBar(b.spent, b.limit, state.budgetWarning)
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val used = state.budgets.map { it.categoryId }.toSet()
        BudgetSheet(
            initial = editing,
            categories = state.expenseCategories.filter { editing?.categoryId == it.id || it.id !in used },
            currency = state.currency,
            onDismiss = { creating = false; editing = null },
            onSave = { cat, amount ->
                editing?.let { old -> if (old.categoryId != cat) vm.delete(old.budgetId) }
                vm.save(cat, amount)
                creating = false
                editing = null
            },
            onDelete = { vm.delete(it); editing = null },
        )
    }
}

@Composable
private fun BudgetSheet(
    initial: BudgetProgress?,
    categories: List<CategoryEntity>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf(initial?.let { Money.toInputText(it.limit, currency) } ?: "") }
    var pickCategory by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText, currency)

    FormSheet(
        title = if (initial == null) "New Budget" else "Edit Budget",
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = categoryId != null && amount != null && amount > 0,
        onConfirm = { onSave(categoryId!!, amount!!) },
    ) {
        if (categories.isEmpty()) {
            EmptyMessage("Every expense category already has a budget.")
        } else {
            Section {
                PickerRow(
                    "Category",
                    categories.firstOrNull { it.id == categoryId }?.let { "${it.emoji}  ${it.name}" } ?: "Choose",
                    onClick = { pickCategory = true },
                )
                FieldRow(label = "Monthly limit") {
                    AppTextField(
                        amountText,
                        { amountText = it },
                        "${Money.symbol(currency)} 0",
                        textAlign = TextAlign.End,
                        textStyle = AppTheme.type.body.tabular(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (initial != null) {
            Section { ActionRow("Remove Budget", { onDelete(initial.budgetId) }, destructive = true) }
        }
    }

    if (pickCategory) {
        OptionSheet(
            title = "Category",
            options = categories,
            selected = categories.firstOrNull { it.id == categoryId },
            label = { it.name },
            leading = { EmojiBadge(it.emoji, Color(it.color), size = 30) },
            onSelect = { categoryId = it.id; pickCategory = false },
            onDismissRequest = { pickCategory = false },
        )
    }
}
