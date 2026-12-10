package app.financetracker.ui.home

import org.koin.compose.koinInject
import app.financetracker.ui.design.LocalAmountPrivacy
import app.financetracker.ui.design.GlassIconButton
import app.financetracker.ui.design.AmountPrivacyOverride
import app.financetracker.data.prefs.AmountPrivacy
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import app.financetracker.ui.design.Sensitivity
import app.financetracker.ui.design.sensitive
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.financetracker.ui.components.StatRow
import app.financetracker.ui.components.TransactionRow
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.design.EmptyMessage
import app.financetracker.ui.design.IconRowInset
import app.financetracker.ui.design.NumericText
import app.financetracker.ui.design.ProgressBar
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.SectionTitle
import app.financetracker.ui.design.Stat
import app.financetracker.ui.design.pressable
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular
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

@Composable
fun HomeScreen(
    onOpenTransaction: (Long) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenBudgets: () -> Unit,
    vm: HomeViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val currency = state.currency
    val c = AppTheme.colors

    // Quick privacy: hide every amount (or show them, if the saved setting hides them) until
    // tapped again or the app is closed. The saved choice lives in Settings.
    val privacy = LocalAmountPrivacy.current
    val privacyOverride = koinInject<AmountPrivacyOverride>()
    val allHidden = privacy == AmountPrivacy.EVERYTHING

    AppScreen(
        title = "Home",
        largeTitle = true,
        actions = {
            GlassIconButton(
                if (allHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                if (allHidden) "Show amounts" else "Hide amounts",
                { privacyOverride.toggle(privacy) },
            )
        },
    ) {
        item { NetWorthCard(state, onOpenAccounts) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(state.month.label(), action = "Details", onAction = onOpenTransactions)
                StatRow {
                    Stat("Income", Money.format(state.totals.income, currency), c.income, Modifier.weight(1f))
                    Stat("Spent", Money.formatSigned(-state.totals.expense, currency), c.expense, Modifier.weight(1f))
                    Stat(
                        "Net",
                        Money.formatSigned(state.totals.net, currency),
                        if (state.totals.net >= 0) c.income else c.expense,
                        Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Budgets", action = "See All", onAction = onOpenBudgets)
                Section {
                    if (state.budgets.isEmpty()) {
                        EmptyMessage("No budgets yet. Set monthly limits in the Budgets tab.")
                    } else {
                        state.budgets.forEach { BudgetMiniRow(it, currency) }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Recent", action = "See All", onAction = onOpenTransactions)
                Section(separatorInset = IconRowInset) {
                    if (state.recent.isEmpty()) {
                        EmptyMessage("No transactions yet. Tap + to record your first one.")
                    } else {
                        state.recent.forEach { item -> TransactionRow(item, currency) { onOpenTransaction(item.tx.id) } }
                    }
                }
            }
        }
    }
}

/** The hero: net worth on a colourful card, the one bold colour on the screen. */
@Composable
private fun NetWorthCard(state: HomeState, onClick: () -> Unit) {
    val c = AppTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(Brush.linearGradient(c.hero))
            .pressable(onClick = onClick)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Net worth", style = AppTheme.type.subheadline.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
        }
        NumericText(
            Money.format(state.netWorth, state.currency),
            AppTheme.type.hero,
            Color.White,
            Modifier.sensitive(Sensitivity.TOTAL, radius = 16.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text(
                "${state.accounts.size} account${if (state.accounts.size == 1) "" else "s"}",
                style = AppTheme.type.subheadline,
                color = Color.White.copy(alpha = 0.85f),
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun BudgetMiniRow(b: BudgetProgress, currency: String) {
    val c = AppTheme.colors
    val color = when {
        b.fraction >= 1f -> c.expense
        b.fraction >= 0.8f -> c.warning
        else -> c.accent
    }
    val daysLeft = YearMonth.now().atEndOfMonth().dayOfMonth - LocalDate.now().dayOfMonth
    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(b.emoji, Color(b.color), size = 30)
            Text(b.name, style = AppTheme.type.body, color = c.label, modifier = Modifier.padding(start = 12.dp).weight(1f))
            Text(
                "${Money.format(b.spent, currency)} of ${Money.format(b.limit, currency)}",
                style = AppTheme.type.footnote.tabular(),
                color = c.secondaryLabel,
                modifier = Modifier.sensitive(),
            )
        }
        ProgressBar(b.fraction, color)
        Text(
            if (b.fraction >= 1f) "Over by ${Money.format(-b.remaining, currency)}"
            else "${Money.format(b.remaining, currency)} left · $daysLeft days to go",
            style = AppTheme.type.footnote,
            color = if (b.fraction >= 1f) c.expense else c.secondaryLabel,
            modifier = Modifier.sensitive(),
        )
    }
}
