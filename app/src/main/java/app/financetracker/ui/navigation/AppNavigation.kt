package app.financetracker.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.financetracker.domain.Period
import app.financetracker.ui.accounts.AccountsScreen
import app.financetracker.ui.backup.BackupScreen
import app.financetracker.ui.budgets.BudgetsScreen
import app.financetracker.ui.categories.CategoriesScreen
import app.financetracker.ui.design.GlassIndication
import app.financetracker.ui.design.GlassIconButton
import app.financetracker.ui.design.LocalBackdrop
import app.financetracker.ui.design.LocalBottomBarHeight
import app.financetracker.ui.design.OverlayHost
import app.financetracker.ui.design.glass
import app.financetracker.ui.home.HomeScreen
import app.financetracker.ui.onboarding.OnboardingScreen
import app.financetracker.ui.reports.CategoryDetailScreen
import app.financetracker.ui.reports.NameDetailScreen
import app.financetracker.ui.reports.ReportsScreen
import app.financetracker.ui.settings.PrivacyPolicyScreen
import app.financetracker.ui.settings.SettingsScreen
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import app.financetracker.ui.transactions.EditTransactionScreen
import app.financetracker.ui.transactions.TransactionsScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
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
@Serializable object PrivacyRoute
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
    TopLevelDestination(HomeRoute, "Home", Icons.Rounded.Home),
    TopLevelDestination(TransactionsRoute, "Activity", Icons.AutoMirrored.Rounded.ReceiptLong),
    TopLevelDestination(BudgetsRoute, "Budgets", Icons.Rounded.Savings),
    TopLevelDestination(ReportsRoute, "Reports", Icons.Rounded.PieChart),
    TopLevelDestination(SettingsRoute, "Settings", Icons.Rounded.Settings),
)

private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private val TabBarHeight = 64.dp

/** Room reserved under tab screens for the floating tab bar and its gap. */
private val TabBarSpace = TabBarHeight + 12.dp

// ---- Transitions: one vocabulary for the whole app --------------------------------------------
// Push: the new screen slides in from the right over the old one, which drifts a third left.
// Modal (new transaction): rises from the bottom over a still screen.
// Tabs: a quick cross-fade.

private fun NavDestination.isTab() = topLevelDestinations.any { hasRoute(it.route::class) }

private fun NavBackStackEntry.isModal() =
    destination.hasRoute(EditTransactionRoute::class) && toRoute<EditTransactionRoute>().id == 0L

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
    initialState.destination.isTab() && targetState.destination.isTab() ||
        initialState.destination.hasRoute(OnboardingRoute::class)

private val slide = Motion.smooth<IntOffset>(IntOffset.VisibilityThreshold)

@Composable
fun FinanceAppRoot(onboardingDone: Boolean) {
    val navController = rememberNavController()
    // Decide the start screen once; later settings changes must not rebuild the graph.
    val startDestination: Any = remember { if (onboardingDone) HomeRoute else OnboardingRoute }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showTabBar = destination?.isTab() == true
    val c = AppTheme.colors

    OverlayHost(bottomInset = if (showTabBar) TabBarSpace else 0.dp) {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize().background(c.background)) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.fillMaxSize().layerBackdrop(backdrop).background(c.background),
                enterTransition = {
                    when {
                        betweenTabs() -> fadeIn(Motion.fade())
                        targetState.isModal() -> slideInVertically(slide) { it }
                        else -> slideInHorizontally(slide) { it }
                    }
                },
                exitTransition = {
                    when {
                        betweenTabs() -> fadeOut(Motion.fade())
                        targetState.isModal() -> ExitTransition.KeepUntilTransitionsFinished
                        else -> slideOutHorizontally(slide) { -it / 3 }
                    }
                },
                popEnterTransition = {
                    when {
                        betweenTabs() -> fadeIn(Motion.fade())
                        initialState.isModal() -> EnterTransition.None
                        else -> slideInHorizontally(slide) { -it / 3 }
                    }
                },
                popExitTransition = {
                    when {
                        betweenTabs() -> fadeOut(Motion.fade())
                        initialState.isModal() -> slideOutVertically(slide) { it }
                        else -> slideOutHorizontally(slide) { it }
                    }
                },
            ) {
                composable<OnboardingRoute> {
                    OnboardingScreen(onFinished = {
                        navController.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
                    })
                }
                composable<HomeRoute> {
                    Tab {
                        HomeScreen(
                            onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                            onOpenAccounts = { navController.navigate(AccountsRoute) },
                            onOpenTransactions = { navController.navigateTopLevel(TransactionsRoute) },
                            onOpenBudgets = { navController.navigateTopLevel(BudgetsRoute) },
                        )
                    }
                }
                composable<TransactionsRoute> {
                    Tab { TransactionsScreen(onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) }) }
                }
                composable<BudgetsRoute> { Tab { BudgetsScreen() } }
                composable<ReportsRoute> {
                    Tab {
                        ReportsScreen(
                            onOpenCategory = { id, p -> navController.navigate(categoryRoute(id, p)) },
                            onOpenName = { name, id, p -> navController.navigate(nameRoute(name, id, p)) },
                        )
                    }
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
                    Tab {
                        SettingsScreen(
                            onOpenAccounts = { navController.navigate(AccountsRoute) },
                            onOpenCategories = { navController.navigate(CategoriesRoute) },
                            onOpenBackup = { navController.navigate(BackupRoute) },
                            onOpenPrivacy = { navController.navigate(PrivacyRoute) },
                            onDataWiped = {
                                navController.navigate(OnboardingRoute) { popUpTo(navController.graph.id) { inclusive = true } }
                            },
                        )
                    }
                }
                composable<AccountsRoute> { AccountsScreen(onBack = { navController.popBackStack() }) }
                composable<CategoriesRoute> { CategoriesScreen(onBack = { navController.popBackStack() }) }
                composable<BackupRoute> { BackupScreen(onBack = { navController.popBackStack() }) }
                composable<PrivacyRoute> { PrivacyPolicyScreen(onBack = { navController.popBackStack() }) }
                composable<EditTransactionRoute> { entry ->
                    val route = entry.toRoute<EditTransactionRoute>()
                    EditTransactionScreen(id = route.id, onDone = { navController.popBackStack() })
                }
            }

            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                AnimatedVisibility(
                    visible = showTabBar,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(slide) { it * 2 } + fadeIn(Motion.fade()),
                    exit = slideOutVertically(slide) { it * 2 } + fadeOut(Motion.fade()),
                ) {
                    TabBar(
                        isSelected = { item -> destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true },
                        onSelect = { navController.navigateTopLevel(it.route) },
                        onAdd = { navController.navigate(EditTransactionRoute()) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Tab(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBottomBarHeight provides TabBarSpace, content = content)
}

/**
 * The floating glass tab bar, with "new transaction" as a separate glass button beside it,
 * as Apple places a search button. The pill behind the selected tab glides with Motion.snappy.
 */
@Composable
private fun TabBar(
    isSelected: (TopLevelDestination) -> Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    onAdd: () -> Unit,
) {
    val c = AppTheme.colors
    val selectedIndex = topLevelDestinations.indexOfFirst(isSelected).coerceAtLeast(0)
    val position by animateFloatAsState(selectedIndex.toFloat(), Motion.snappy(), label = "tab")
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(TabBarHeight)
                .glass(AppShapes.capsule)
                .padding(4.dp),
        ) {
            val tabWidth = maxWidth / topLevelDestinations.size
            Box(
                Modifier
                    .offset(x = tabWidth * position)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(AppShapes.capsule)
                    .background(c.label.copy(alpha = if (c.isDark) 0.14f else 0.07f)),
            )
            Row(Modifier.fillMaxSize()) {
                topLevelDestinations.forEachIndexed { i, item ->
                    val selected = i == selectedIndex
                    val tint = if (selected) c.accent else c.label
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(remember { MutableInteractionSource() }, GlassIndication, role = Role.Tab) { onSelect(item) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                        Text(
                            item.label,
                            style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        GlassIconButton(Icons.Rounded.Add, "New transaction", onAdd, size = TabBarHeight, tint = c.accent)
    }
}
