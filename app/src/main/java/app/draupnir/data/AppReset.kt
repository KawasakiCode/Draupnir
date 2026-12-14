package app.draupnir.data

import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.security.BiometricKey

/** Puts the app back as it was on first launch: no data, no settings, no app lock. */
class AppReset(
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
    private val biometricKey: BiometricKey,
) {
    suspend fun eraseEverything() {
        repo.wipeAll()
        settings.reset()
        biometricKey.delete()
    }
}
