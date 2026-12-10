package app.financetracker.di

import app.financetracker.backup.AutoBackupRunner
import app.financetracker.backup.AutoBackupScheduler
import app.financetracker.backup.BackupManager
import app.financetracker.backup.PasswordVault
import app.financetracker.ui.backup.AutoBackupViewModel
import app.financetracker.data.LedgerRepository
import app.financetracker.ui.backup.BackupViewModel
import app.financetracker.data.db.AppDatabase
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.security.AppLock
import app.financetracker.ui.design.AmountPrivacyOverride
import app.financetracker.ui.accounts.AccountsViewModel
import app.financetracker.ui.budgets.BudgetsViewModel
import app.financetracker.ui.categories.CategoriesViewModel
import app.financetracker.ui.home.HomeViewModel
import app.financetracker.ui.onboarding.OnboardingViewModel
import app.financetracker.domain.Period
import app.financetracker.ui.reports.CategoryDetailViewModel
import app.financetracker.ui.reports.NameDetailViewModel
import app.financetracker.ui.reports.ReportsViewModel
import app.financetracker.ui.settings.SettingsViewModel
import app.financetracker.ui.transactions.EditTransactionViewModel
import app.financetracker.ui.transactions.TransactionsViewModel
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
    viewModel { (id: Long, period: Period) -> CategoryDetailViewModel(id, period, get(), get()) }
    viewModel { (name: String, id: Long, period: Period) -> NameDetailViewModel(name, id, period, get(), get()) }
}
