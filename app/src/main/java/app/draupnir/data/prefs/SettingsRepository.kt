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
import app.draupnir.security.PasscodeKind
import app.draupnir.security.StoredPasscode
import java.util.Base64
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    /**
     * Set when app lock is on. Device-specific like automatic backups, so not part of backup
     * files; the passcode itself is only kept as a hash, see [SettingsRepository.storedPasscode].
     */
    val passcodeKind: PasscodeKind? = null,
    /** Digits in the PIN, so the PIN pad can check it as soon as the last one is in. */
    val passcodeLength: Int = 0,
    /** Fingerprint may unlock instead of the passcode. */
    val fingerprintUnlock: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** Also device-specific, like app lock. */
    val amountPrivacy: AmountPrivacy = AmountPrivacy.OFF,
) {
    val appLockEnabled: Boolean get() = passcodeKind != null
}

/** Wrong passcodes in a row, and when the last one was typed (wall clock). */
data class FailedAttempts(val count: Int = 0, val lastAt: Long = 0)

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
        val passcodeKind = stringPreferencesKey("passcode_kind")
        val passcodeLength = intPreferencesKey("passcode_length")
        val passcodeSalt = stringPreferencesKey("passcode_salt")
        val passcodeHash = stringPreferencesKey("passcode_hash")
        val passcodeIterations = intPreferencesKey("passcode_iterations")
        val fingerprintUnlock = booleanPreferencesKey("fingerprint_unlock")
        val failedAttempts = intPreferencesKey("failed_attempts")
        val lastFailedAttempt = longPreferencesKey("last_failed_attempt")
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
            passcodeKind = p.passcodeOrNull()?.kind,
            passcodeLength = p.passcodeOrNull()?.length ?: 0,
            fingerprintUnlock = p.passcodeOrNull() != null && p[Keys.fingerprintUnlock] == true,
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

    private fun Preferences.passcodeOrNull(): StoredPasscode? {
        val kind = this[Keys.passcodeKind]?.let { runCatching { PasscodeKind.valueOf(it) }.getOrNull() } ?: return null
        val salt = this[Keys.passcodeSalt] ?: return null
        val hash = this[Keys.passcodeHash] ?: return null
        val decoder = Base64.getDecoder()
        return StoredPasscode(kind, this[Keys.passcodeLength] ?: 0, decoder.decode(salt), decoder.decode(hash), this[Keys.passcodeIterations] ?: 0)
    }

    suspend fun storedPasscode(): StoredPasscode? = context.dataStore.data.first().passcodeOrNull()

    /** Turns app lock on, or changes the passcode. Earlier wrong attempts are forgotten. */
    suspend fun setPasscode(passcode: StoredPasscode) {
        val encoder = Base64.getEncoder()
        context.dataStore.edit {
            it[Keys.passcodeKind] = passcode.kind.name
            it[Keys.passcodeLength] = passcode.length
            it[Keys.passcodeSalt] = encoder.encodeToString(passcode.salt)
            it[Keys.passcodeHash] = encoder.encodeToString(passcode.hash)
            it[Keys.passcodeIterations] = passcode.iterations
            it.remove(Keys.failedAttempts)
            it.remove(Keys.lastFailedAttempt)
        }
    }

    /** Turns app lock off. */
    suspend fun clearPasscode() {
        context.dataStore.edit {
            listOf(Keys.passcodeKind, Keys.passcodeSalt, Keys.passcodeHash).forEach(it::remove)
            listOf(Keys.passcodeLength, Keys.passcodeIterations, Keys.failedAttempts).forEach(it::remove)
            it.remove(Keys.lastFailedAttempt)
            it.remove(Keys.fingerprintUnlock)
        }
    }

    suspend fun setFingerprintUnlock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.fingerprintUnlock] = enabled }
    }

    suspend fun failedAttempts(): FailedAttempts = context.dataStore.data.first().let {
        FailedAttempts(it[Keys.failedAttempts] ?: 0, it[Keys.lastFailedAttempt] ?: 0)
    }

    suspend fun recordFailedAttempt(at: Long): FailedAttempts {
        var result = FailedAttempts()
        context.dataStore.edit {
            result = FailedAttempts((it[Keys.failedAttempts] ?: 0) + 1, at)
            it[Keys.failedAttempts] = result.count
            it[Keys.lastFailedAttempt] = at
        }
        return result
    }

    suspend fun clearFailedAttempts() {
        context.dataStore.edit {
            it.remove(Keys.failedAttempts)
            it.remove(Keys.lastFailedAttempt)
        }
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
