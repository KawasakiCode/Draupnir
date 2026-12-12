package app.draupnir.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.draupnir.backup.AutoBackupFrequency
import app.draupnir.domain.BudgetLevel
import app.draupnir.security.LockTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Which amounts are blurred on screen. */
enum class AmountPrivacy(val label: String) {
    OFF("Off"),
    TOTALS("Totals only"),
    EVERYTHING("All amounts"),
}

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val onboardingDone: Boolean,
    val currencyCode: String,
    val themeMode: ThemeMode,
    /** Percentage of a budget at which its bar turns amber. */
    val budgetWarning: Int = BudgetLevel.DEFAULT_WARNING,
    /** Device-specific like automatic backups: not part of backup files. */
    val appLockEnabled: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** Also device-specific, like app lock. */
    val amountPrivacy: AmountPrivacy = AmountPrivacy.OFF,
)

/**
 * Automatic backup setup. Device-specific, so it is not part of backup files: the folder
 * permission and the Keystore-protected password only work on this phone.
 */
data class AutoBackupConfig(
    val frequency: AutoBackupFrequency = AutoBackupFrequency.OFF,
    /** Tree URI of the chosen folder, with a persisted read/write grant. */
    val folderUri: String? = null,
    /** Password encrypted by [app.draupnir.backup.PasswordVault]; never stored in plain text. */
    val encryptedPassword: String? = null,
    val lastSuccessAt: Long? = null,
    val lastError: String? = null,
) {
    val isReady: Boolean get() = folderUri != null && encryptedPassword != null
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val currency = stringPreferencesKey("currency")
        val theme = stringPreferencesKey("theme")
        val budgetWarning = intPreferencesKey("budget_warning")
        val autoFrequency = stringPreferencesKey("auto_backup_frequency")
        val autoFolder = stringPreferencesKey("auto_backup_folder")
        val autoPassword = stringPreferencesKey("auto_backup_password")
        val autoLastSuccess = longPreferencesKey("auto_backup_last_success")
        val autoLastError = stringPreferencesKey("auto_backup_last_error")
        val appLock = booleanPreferencesKey("app_lock")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val amountPrivacy = stringPreferencesKey("amount_privacy")
    }

    val autoBackup: Flow<AutoBackupConfig> = context.dataStore.data.map { p ->
        AutoBackupConfig(
            frequency = p[Keys.autoFrequency]?.let { runCatching { AutoBackupFrequency.valueOf(it) }.getOrNull() }
                ?: AutoBackupFrequency.OFF,
            folderUri = p[Keys.autoFolder],
            encryptedPassword = p[Keys.autoPassword],
            lastSuccessAt = p[Keys.autoLastSuccess],
            lastError = p[Keys.autoLastError],
        )
    }

    suspend fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        context.dataStore.edit { it[Keys.autoFrequency] = frequency.name }
    }

    // Changing the folder or password clears the last error: it described the old setup.
    suspend fun setAutoBackupFolder(uri: String) {
        context.dataStore.edit {
            it[Keys.autoFolder] = uri
            it.remove(Keys.autoLastError)
        }
    }

    suspend fun setAutoBackupPassword(encrypted: String) {
        context.dataStore.edit {
            it[Keys.autoPassword] = encrypted
            it.remove(Keys.autoLastError)
        }
    }

    suspend fun recordAutoBackupSuccess(at: Long) {
        context.dataStore.edit {
            it[Keys.autoLastSuccess] = at
            it.remove(Keys.autoLastError)
        }
    }

    suspend fun recordAutoBackupError(message: String) {
        context.dataStore.edit { it[Keys.autoLastError] = message }
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            onboardingDone = p[Keys.onboardingDone] ?: false,
            currencyCode = p[Keys.currency] ?: "EUR",
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            budgetWarning = p[Keys.budgetWarning] ?: BudgetLevel.DEFAULT_WARNING,
            appLockEnabled = p[Keys.appLock] ?: false,
            lockTimeout = p[Keys.lockTimeout]?.let { runCatching { LockTimeout.valueOf(it) }.getOrNull() }
                ?: LockTimeout.IMMEDIATELY,
            amountPrivacy = p[Keys.amountPrivacy]?.let { runCatching { AmountPrivacy.valueOf(it) }.getOrNull() }
                ?: AmountPrivacy.OFF,
        )
    }

    val currency: Flow<String> = settings.map { it.currencyCode }

    suspend fun completeOnboarding(currencyCode: String) {
        context.dataStore.edit {
            it[Keys.currency] = currencyCode
            it[Keys.onboardingDone] = true
        }
    }

    suspend fun setCurrency(currencyCode: String) {
        context.dataStore.edit { it[Keys.currency] = currencyCode }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.theme] = mode.name }
    }

    suspend fun setBudgetWarning(percent: Int) {
        context.dataStore.edit { it[Keys.budgetWarning] = percent.coerceIn(BudgetLevel.WARNING_RANGE) }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.appLock] = enabled }
    }

    suspend fun setAmountPrivacy(privacy: AmountPrivacy) {
        context.dataStore.edit { it[Keys.amountPrivacy] = privacy.name }
    }

    suspend fun setLockTimeout(timeout: LockTimeout) {
        context.dataStore.edit { it[Keys.lockTimeout] = timeout.name }
    }

    /** Applies the settings from a restored backup and marks setup as done. */
    suspend fun applyRestored(currencyCode: String, themeMode: String, budgetWarning: Int) {
        context.dataStore.edit {
            it[Keys.currency] = currencyCode
            it[Keys.theme] = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM).name
            it[Keys.budgetWarning] = budgetWarning.coerceIn(BudgetLevel.WARNING_RANGE)
            it[Keys.onboardingDone] = true
        }
    }

    suspend fun reset() {
        context.dataStore.edit { it.clear() }
    }
}
