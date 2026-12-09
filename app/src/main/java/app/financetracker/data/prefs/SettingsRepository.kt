package app.financetracker.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val onboardingDone: Boolean,
    val currencyCode: String,
    val themeMode: ThemeMode,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val currency = stringPreferencesKey("currency")
        val theme = stringPreferencesKey("theme")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            onboardingDone = p[Keys.onboardingDone] ?: false,
            currencyCode = p[Keys.currency] ?: "EUR",
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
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

    /** Applies the settings from a restored backup and marks setup as done. */
    suspend fun applyRestored(currencyCode: String, themeMode: String) {
        context.dataStore.edit {
            it[Keys.currency] = currencyCode
            it[Keys.theme] = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM).name
            it[Keys.onboardingDone] = true
        }
    }

    suspend fun reset() {
        context.dataStore.edit { it.clear() }
    }
}
