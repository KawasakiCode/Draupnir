package app.draupnir.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.draupnir.domain.Period
import app.draupnir.ui.accounts.AccountsScreen
import app.draupnir.ui.backup.BackupScreen
import app.draupnir.ui.budgets.BudgetsScreen
import app.draupnir.ui.categories.CategoriesScreen
import app.draupnir.ui.design.GlassIndication
import app.draupnir.ui.design.GlassIconButton
import app.draupnir.ui.design.LocalBackdrop
import app.draupnir.ui.design.LocalBottomBarHeight
import app.draupnir.ui.design.OverlayHost
import app.draupnir.ui.design.glass
import app.draupnir.ui.home.HomeScreen
import app.draupnir.ui.onboarding.OnboardingScreen
import app.draupnir.ui.reports.CategoryDetailScreen
import app.draupnir.ui.reports.NameDetailScreen
import app.draupnir.ui.reports.ReportsScreen
import app.draupnir.ui.settings.PrivacyPolicyScreen
import app.draupnir.ui.settings.SettingsScreen
import app.draupnir.ui.repeating.RepeatingScreen
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.Motion
import app.draupnir.ui.transactions.EditTransactionScreen
import app.draupnir.ui.transactions.TransactionsScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import app.draupnir.ui.design.LocalAmountPrivacy
import app.draupnir.ui.design.AmountPrivacyOverride
import app.draupnir.data.prefs.AmountPrivacy
import androidx.compose.runtime.collectAsState
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.HorizontalPager
import androidx.activity.compose.BackHandler

@Serializable object OnboardingRoute
/** The five tabs, as pages of one horizontal pager so they can be swiped between. */
@Serializable object TabsRoute
@Serializable object AccountsRoute
@Serializable object CategoriesRoute
@Serializable object RepeatingRoute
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

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    ACTIVITY("Activity", Icons.AutoMirrored.Rounded.ReceiptLong),
    BUDGETS("Budgets", Icons.Rounded.Savings),
    REPORTS("Reports", Icons.Rounded.PieChart),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

private val TabBarHeight = 64.dp

/** Room reserved under tab screens for the floating tab bar and its gap. */
private val TabBarSpace = TabBarHeight + 12.dp

// ---- Transitions: one vocabulary for the whole app --------------------------------------------
// Push: the new screen slides in from the right over the old one, which drifts a third left.
// Modal (new transaction): rises from the bottom over a still screen.
// Tabs: pages side by side, swiped or glided to with Motion.smooth.
// Leaving the welcome screens: a quick cross-fade.

private fun NavBackStackEntry.isModal() =
    destination.hasRoute(EditTransactionRoute::class) && toRoute<EditTransactionRoute>().id == 0L

private fun AnimatedContentTransitionScope<NavBackStackEntry>.fromOnboarding() =
    initialState.destination.hasRoute(OnboardingRoute::class)

private val slide = Motion.smooth<IntOffset>(IntOffset.VisibilityThreshold)

@Composable
fun FinanceAppRoot(onboardingDone: Boolean, amountPrivacy: AmountPrivacy) {
    val navController = rememberNavController()
    // Decide the start screen once; later settings changes must not rebuild the graph.
    val startDestination: Any = remember { if (onboardingDone) TabsRoute else OnboardingRoute }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val showTabBar = backStackEntry?.destination?.hasRoute(TabsRoute::class) == true
    val c = AppTheme.colors
    // Hoisted so the tab bar, which sits outside the NavHost, can follow the swipe.
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val openTab: (Tab) -> Unit = { tab -> scope.launch { pager.animateScrollToPage(tab.ordinal, animationSpec = Motion.smooth()) } }

    // Erasing everything, from Settings or from "Forgot PIN?" on the lock screen, undoes
    // setup: go back to the welcome screen with nothing left behind it.
    LaunchedEffect(onboardingDone) {
        if (!onboardingDone && navController.currentDestination?.hasRoute(OnboardingRoute::class) == false) {
            navController.navigate(OnboardingRoute) { popUpTo(navController.graph.id) { inclusive = true } }
        }
    }

    // The eye button on Home can override the saved choice until the app is closed.
    val override by koinInject<AmountPrivacyOverride>().value.collectAsState()

    CompositionLocalProvider(LocalAmountPrivacy provides (override ?: amountPrivacy)) {
        OverlayHost(bottomInset = if (showTabBar) TabBarSpace else 0.dp) {
            val backdrop = rememberLayerBackdrop()
            Box(Modifier.fillMaxSize().background(c.background)) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize().layerBackdrop(backdrop).background(c.background),
                    enterTransition = {
                        when {
                            fromOnboarding() -> fadeIn(Motion.fade())
                            targetState.isModal() -> slideInVertically(slide) { it }
                            else -> slideInHorizontally(slide) { it }
                        }
                    },
                    exitTransition = {
                        when {
                            fromOnboarding() -> fadeOut(Motion.fade())
                            targetState.isModal() -> ExitTransition.KeepUntilTransitionsFinished
                            else -> slideOutHorizontally(slide) { -it / 3 }
                        }
                    },
                    popEnterTransition = {
                        when {
                            fromOnboarding() -> fadeIn(Motion.fade())
                            initialState.isModal() -> EnterTransition.None
                            else -> slideInHorizontally(slide) { -it / 3 }
                        }
                    },
                    popExitTransition = {
                        when {
                            fromOnboarding() -> fadeOut(Motion.fade())
                            initialState.isModal() -> slideOutVertically(slide) { it }
                            else -> slideOutHorizontally(slide) { it }
                        }
                    },
                ) {
                    composable<OnboardingRoute> {
                        OnboardingScreen(onFinished = {
                            // A fresh start opens on Home, even if Settings was the last tab before erasing.
                            scope.launch { pager.scrollToPage(Tab.HOME.ordinal) }
                            navController.navigate(TabsRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
                        })
                    }
                    composable<TabsRoute> {
                        // Back on another tab returns to Home before it leaves the app.
                        BackHandler(enabled = pager.currentPage != Tab.HOME.ordinal) { openTab(Tab.HOME) }
                        HorizontalPager(
                            state = pager,
                            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = Motion.smooth()),
                            key = { it },
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            CompositionLocalProvider(LocalBottomBarHeight provides TabBarSpace) {
                                when (Tab.entries[page]) {
                                    Tab.HOME -> HomeScreen(
                                        onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) },
                                        onOpenAccounts = { navController.navigate(AccountsRoute) },
                                        onOpenTransactions = { openTab(Tab.ACTIVITY) },
                                        onOpenBudgets = { openTab(Tab.BUDGETS) },
                                    )
                                    Tab.ACTIVITY -> TransactionsScreen(onOpenTransaction = { navController.navigate(EditTransactionRoute(it)) })
                                    Tab.BUDGETS -> BudgetsScreen()
                                    Tab.REPORTS -> ReportsScreen(
                                        onOpenCategory = { id, p -> navController.navigate(categoryRoute(id, p)) },
                                        onOpenName = { name, id, p -> navController.navigate(nameRoute(name, id, p)) },
                                    )
                                    Tab.SETTINGS -> SettingsScreen(
                                        onOpenAccounts = { navController.navigate(AccountsRoute) },
                                        onOpenCategories = { navController.navigate(CategoriesRoute) },
                                        onOpenRepeating = { navController.navigate(RepeatingRoute) },
                                        onOpenBackup = { navController.navigate(BackupRoute) },
                                        onOpenPrivacy = { navController.navigate(PrivacyRoute) },
                                        onDataWiped = {
                                            navController.navigate(OnboardingRoute) { popUpTo(navController.graph.id) { inclusive = true } }
                                        },
                                    )
                                }
                            }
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
                    composable<AccountsRoute> { AccountsScreen(onBack = { navController.popBackStack() }) }
                    composable<CategoriesRoute> { CategoriesScreen(onBack = { navController.popBackStack() }) }
                    composable<RepeatingRoute> { RepeatingScreen(onBack = { navController.popBackStack() }) }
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
                            position = { pager.currentPage + pager.currentPageOffsetFraction },
                            onSelect = openTab,
                            onAdd = { navController.navigate(EditTransactionRoute()) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The floating glass tab bar, with "new transaction" as a separate glass button beside it,
 * as Apple places a search button. The pill behind the selected tab glides with Motion.snappy.
 */
@Composable
private fun TabBar(
    position: () -> Float,
    onSelect: (Tab) -> Unit,
    onAdd: () -> Unit,
) {
    val c = AppTheme.colors
    // The pager's scroll position, so the pill tracks a swipe as it happens.
    val at = position()
    val selectedIndex = at.roundToInt().coerceIn(0, Tab.entries.lastIndex)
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
            val tabWidth = maxWidth / Tab.entries.size
            Box(
                Modifier
                    .offset(x = tabWidth * at)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(AppShapes.capsule)
                    .background(c.label.copy(alpha = if (c.isDark) 0.14f else 0.07f)),
            )
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEachIndexed { i, item ->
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
