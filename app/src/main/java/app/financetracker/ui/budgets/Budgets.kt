package app.financetracker.ui.budgets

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.financetracker.data.BudgetProgress
import app.financetracker.data.LedgerRepository
import app.financetracker.data.db.CategoryEntity
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.CategoryKind
import app.financetracker.domain.Money
import app.financetracker.ui.components.EmojiBadge
import app.financetracker.ui.components.EmptyState
import app.financetracker.ui.components.MonthSwitcher
import app.financetracker.ui.components.SelectorField
import app.financetracker.ui.theme.expenseColor
import app.financetracker.ui.theme.warningColor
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
) {
    val totalLimit: Long get() = budgets.sumOf { it.limit }
    val totalSpent: Long get() = budgets.sumOf { it.spent }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(private val repo: LedgerRepository, settings: SettingsRepository) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<BudgetsState> = combine(
        settings.currency,
        month,
        month.flatMapLatest { repo.budgetProgress(it) },
        repo.categories(CategoryKind.EXPENSE),
    ) { c, m, b, cats -> BudgetsState(c, m, b, cats) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsState())

    fun setMonth(m: YearMonth) { month.value = m }
    fun save(categoryId: Long, amount: Long) = viewModelScope.launch { repo.saveBudget(categoryId, amount) }
    fun delete(budgetId: Long) = viewModelScope.launch { repo.deleteBudget(budgetId) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(vm: BudgetsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<BudgetProgress?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Budgets") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "Add budget") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { MonthSwitcher(state.month, vm::setMonth) }
            if (state.budgets.isNotEmpty()) {
                item {
                    val f = if (state.totalLimit > 0) state.totalSpent.toFloat() / state.totalLimit else 0f
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spent of budgeted", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${Money.format(state.totalSpent, state.currency)} of ${Money.format(state.totalLimit, state.currency)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            BudgetBar(f)
                            if (state.month == YearMonth.now() && state.totalLimit > state.totalSpent) {
                                val daysLeft = (state.month.atEndOfMonth().dayOfMonth - LocalDate.now().dayOfMonth + 1).coerceAtLeast(1)
                                Text(
                                    "Safe to spend: ${Money.format((state.totalLimit - state.totalSpent) / daysLeft, state.currency)} per day",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
            if (state.budgets.isEmpty()) {
                item { EmptyState("No budgets yet. Tap + to set a monthly limit for a category.") }
            }
            items(state.budgets, key = { it.budgetId }) { b ->
                Card(modifier = Modifier.fillMaxWidth().clickable { editing = b }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmojiBadge(b.emoji, Color(b.color), size = 36)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(b.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (b.remaining >= 0) "${Money.format(b.remaining, state.currency)} left"
                                    else "Over by ${Money.format(-b.remaining, state.currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (b.remaining >= 0) MaterialTheme.colorScheme.onSurfaceVariant else expenseColor,
                                )
                            }
                            Text(
                                "${Money.format(b.spent, state.currency)} / ${Money.format(b.limit, state.currency)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        BudgetBar(b.fraction)
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val used = state.budgets.map { it.categoryId }.toSet()
        BudgetDialog(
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
private fun BudgetBar(fraction: Float) {
    val color = when {
        fraction >= 1f -> expenseColor
        fraction >= 0.8f -> warningColor
        else -> MaterialTheme.colorScheme.primary
    }
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = color,
        strokeCap = StrokeCap.Round,
        modifier = Modifier.fillMaxWidth().height(10.dp),
    )
}

@Composable
private fun BudgetDialog(
    initial: BudgetProgress?,
    categories: List<CategoryEntity>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf(initial?.let { Money.toInputText(it.limit, currency) } ?: "") }
    val amount = Money.parse(amountText, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New budget" else "Edit budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (categories.isEmpty()) {
                    Text("Every expense category already has a budget.")
                } else {
                    SelectorField(
                        label = "Category",
                        selectedText = categories.firstOrNull { it.id == categoryId }?.let { "${it.emoji}  ${it.name}" } ?: "",
                        options = categories,
                        optionText = { "${it.emoji}  ${it.name}" },
                        onSelect = { categoryId = it.id },
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monthly limit") },
                    prefix = { Text(Money.symbol(currency) + " ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial.budgetId) }) {
                        Text("Remove budget", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = categoryId != null && amount != null && amount > 0,
                onClick = { onSave(categoryId!!, amount!!) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
