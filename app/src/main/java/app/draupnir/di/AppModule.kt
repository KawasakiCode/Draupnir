package app.draupnir.di

import app.draupnir.backup.AutoBackupRunner
import app.draupnir.backup.AutoBackupScheduler
import app.draupnir.backup.BackupManager
import app.draupnir.backup.PasswordVault
import app.draupnir.ui.backup.AutoBackupViewModel
import app.draupnir.data.LedgerRepository
import app.draupnir.ui.backup.BackupViewModel
import app.draupnir.data.db.AppDatabase
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.data.AppReset
import app.draupnir.security.AppLock
import app.draupnir.security.BiometricKey
import app.draupnir.security.PasscodeLock
import app.draupnir.ui.design.AmountPrivacyOverride
import app.draupnir.ui.accounts.AccountsViewModel
import app.draupnir.ui.budgets.BudgetsViewModel
import app.draupnir.ui.categories.CategoriesViewModel
import app.draupnir.ui.home.HomeViewModel
import app.draupnir.ui.onboarding.OnboardingViewModel
import app.draupnir.domain.Period
import app.draupnir.ui.reports.CategoryDetailViewModel
import app.draupnir.ui.reports.NameDetailViewModel
import app.draupnir.ui.reports.ReportsViewModel
import app.draupnir.ui.settings.SettingsViewModel
import app.draupnir.ui.repeating.RepeatingViewModel
import app.draupnir.ui.transactions.EditTransactionViewModel
import app.draupnir.ui.transactions.TransactionsViewModel
import android.os.SystemClock
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {
    single { AppDatabase.build(androidContext()) }
    single { LedgerRepository(get()) }
    single { SettingsRepository(androidContext()) }
    single { BackupManager(androidContext(), get(), get()) }
    single { PasswordVault() }
    single { AutoBackupRunner(androidContext(), get(), get(), get()) }
    single { AutoBackupScheduler(androidContext()) }
    single { AppLock { SystemClock.elapsedRealtime() } }
    single { BiometricKey() }
    single { PasscodeLock(get(), get()) }
    single { AppReset(get(), get(), get()) }
    single { AmountPrivacyOverride() }
    viewModelOf(::BackupViewModel)
    viewModel { AutoBackupViewModel(androidContext(), get(), get(), get(), get()) }

    viewModelOf(::OnboardingViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::TransactionsViewModel)
    viewModel { (id: Long) -> EditTransactionViewModel(id, get(), get()) }
    viewModelOf(::AccountsViewModel)
    viewModelOf(::BudgetsViewModel)
    viewModelOf(::ReportsViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::CategoriesViewModel)
    viewModelOf(::RepeatingViewModel)
    viewModel { (id: Long, period: Period) -> CategoryDetailViewModel(id, period, get(), get()) }
    viewModel { (name: String, id: Long, period: Period) -> NameDetailViewModel(name, id, period, get(), get()) }
}
