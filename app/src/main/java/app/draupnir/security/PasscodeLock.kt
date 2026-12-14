package app.draupnir.security

import app.draupnir.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

sealed interface PasscodeCheck {
    data object Correct : PasscodeCheck

    /** [waitMillis] is above zero when this guess used up the free attempts. */
    data class Wrong(val waitMillis: Long) : PasscodeCheck

    /** Too many wrong guesses: nothing was checked. */
    data class Wait(val waitMillis: Long) : PasscodeCheck
}

/**
 * Sets, checks and removes the app's passcode. Every check goes through here, from the lock
 * screen and from Settings alike, so wrong guesses count in one place and survive restarts.
 */
class PasscodeLock(
    private val settings: SettingsRepository,
    private val biometricKey: BiometricKey,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Time to wait before the next guess is allowed; zero when one may be made now. */
    suspend fun waitMillis(): Long {
        val failed = settings.failedAttempts()
        return Lockout.waitMillis(failed.count, failed.lastAt, now())
    }

    suspend fun check(secret: String): PasscodeCheck {
        waitMillis().let { if (it > 0) return PasscodeCheck.Wait(it) }
        val stored = settings.storedPasscode() ?: return PasscodeCheck.Correct
        val matches = withContext(Dispatchers.Default) { Passcodes.matches(stored, secret) }
        if (matches) {
            settings.clearFailedAttempts()
            return PasscodeCheck.Correct
        }
        val failed = settings.recordFailedAttempt(now())
        return PasscodeCheck.Wrong(Lockout.delayMillis(failed.count))
    }

    /** A fingerprint proves the owner as well as the passcode does. */
    suspend fun fingerprintAccepted() = settings.clearFailedAttempts()

    suspend fun set(kind: PasscodeKind, secret: String) {
        val stored = withContext(Dispatchers.Default) { Passcodes.create(kind, secret) }
        settings.setPasscode(stored)
    }

    suspend fun remove() {
        settings.clearPasscode()
        biometricKey.delete()
    }

    /**
     * Makes a new fingerprint key and returns a cipher for it, for the prompt that confirms
     * fingerprint unlock works before it is turned on. Null if the key could not be used.
     */
    suspend fun prepareFingerprint(): Cipher? = withContext(Dispatchers.Default) {
        runCatching { biometricKey.create() }.getOrNull() ?: return@withContext null
        biometricKey.cipher()
    }

    suspend fun turnOnFingerprint() = settings.setFingerprintUnlock(true)

    suspend fun turnOffFingerprint() {
        biometricKey.delete()
        settings.setFingerprintUnlock(false)
    }
}
