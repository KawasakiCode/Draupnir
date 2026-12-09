package app.financetracker.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.financetracker.ui.accounts.AccountsScreen
import app.financetracker.ui.backup.BackupScreen
import app.financetracker.ui.budgets.BudgetsScreen
import app.financetracker.ui.categories.CategoriesScreen
import app.financetracker.ui.home.HomeScreen
import app.financetracker.ui.onboarding.OnboardingScreen
import app.financetracker.domain.Period
import app.financetracker.ui.reports.CategoryDetailScreen
import app.financetracker.ui.reports.NameDetailScreen
import app.financetracker.ui.reports.ReportsScreen
import app.financetracker.ui.settings.SettingsScreen
import app.financetracker.ui.transactions.EditTransactionScreen
import app.financetracker.ui.transactions.TransactionsScreen
import kotlinx.serialization.Serializable

@Serializable object OnboardingRoute
@Serializable object HomeRoute
@Serializable object TransactionsRoute
@Serializable object BudgetsRoute
@Serializable object ReportsRoute
@Serializable object SettingsRoute
@Serializable object AccountsRoute
@Serializable object CategoriesRoute
@Serializable object BackupRoute
@Serializable data class EditTransactionRoute(val id: Long = 0L)

// Report drill-downs carry the period they were opened from; categoryId -1 = uncategorised.
@Serializable data class CategoryDetailRoute(val categoryId: Long, val periodKind: String, val year: Int, val month: Int) {
    val period: Period get() = Period.of(periodKind, year, month)
}

@Serializable data class NameDetailRoute(
    val name: String,
    val categoryId: Long,
    val periodKind: String,
    val year: Int,
    val month: Int,
) {
    val period: Period get() = Period.of(periodKind, year, month)
}

private fun categoryRoute(id: Long, p: Period) = CategoryDetailRoute(id, p.kind.name, p.anchor.year, p.anchor.monthValue)

private fun nameRoute(name: String, id: Long, p: Period) =
    NameDetailRoute(name, id, p.kind.name, p.anchor.year, p.anchor.monthValue)

private data class TopLevelDestination(val route: Any, val label: String, val icon: ImageVector)

private val topLevelDestinations = listOf(
    TopLevelDestination(HomeRoute, "Home", Icons.Outlined.Home),
    TopLevelDestination(TransactionsRoute, "Activity", Icons.AutoMirrored.Outlined.ReceiptLong),
    TopLevelDestination(BudgetsRoute, "Budgets", Icons.Outlined.Savings),
    TopLevelDestination(ReportsRoute, "Reports", Icons.Outlined.PieChart),
    TopLevelDestination(SettingsRoute, "Settings", Icons.Outlined.Settings),
)

private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun FinanceAppRoot(onboardingDone: Boolean) {
    val navController = rememberNavController()
    // Decide the start screen once; later settings changes must not rebuild the graph.
    val startDestination: Any = remember { if (onboardingDone) HomeRoute else OnboardingRoute }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = topLevelDestinations.any { destination?.hasRoute(it.route::class) == true }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevelDestinations.forEach { item ->
                        val selected = destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(onFinished = {
                    navController.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
                })
            }
            composable<HomeRoute> {
                HomeScreen(
                    onAddTransaction = { navController.navigate(EditTransactionRoute()) },
                    onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                    onOpenAccounts = { navController.navigate(AccountsRoute) },
                    onOpenTransactions = { navController.navigateTopLevel(TransactionsRoute) },
                    onOpenBudgets = { navController.navigateTopLevel(BudgetsRoute) },
                )
            }
            composable<TransactionsRoute> {
                TransactionsScreen(
                    onAddTransaction = { navController.navigate(EditTransactionRoute()) },
                    onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                )
            }
            composable<BudgetsRoute> { BudgetsScreen() }
            composable<ReportsRoute> {
                ReportsScreen(
                    onOpenCategory = { id, p -> navController.navigate(categoryRoute(id, p)) },
                    onOpenName = { name, id, p -> navController.navigate(nameRoute(name, id, p)) },
                )
            }
            composable<CategoryDetailRoute> { entry ->
                val route = entry.toRoute<CategoryDetailRoute>()
                CategoryDetailScreen(
                    categoryId = route.categoryId,
                    initialPeriod = route.period,
                    onBack = { navController.popBackStack() },
                    onOpenName = { name, id, p -> navController.navigate(nameRoute(name, id, p)) },
                    onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                )
            }
            composable<NameDetailRoute> { entry ->
                val route = entry.toRoute<NameDetailRoute>()
                NameDetailScreen(
                    name = route.name,
                    categoryId = route.categoryId,
                    initialPeriod = route.period,
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenAccounts = { navController.navigate(AccountsRoute) },
                    onOpenCategories = { navController.navigate(CategoriesRoute) },
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onDataWiped = {
                        navController.navigate(OnboardingRoute) { popUpTo(navController.graph.id) { inclusive = true } }
                    },
                )
            }
            composable<AccountsRoute> { AccountsScreen(onBack = { navController.popBackStack() }) }
            composable<CategoriesRoute> { CategoriesScreen(onBack = { navController.popBackStack() }) }
            composable<BackupRoute> { BackupScreen(onBack = { navController.popBackStack() }) }
            composable<EditTransactionRoute> { entry ->
                val route = entry.toRoute<EditTransactionRoute>()
                EditTransactionScreen(id = route.id, onDone = { navController.popBackStack() })
            }
        }
    }
}
