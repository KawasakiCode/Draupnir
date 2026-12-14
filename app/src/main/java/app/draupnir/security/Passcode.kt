package app.draupnir.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** What the user types to unlock the app. */
enum class PasscodeKind(val noun: String) {
    PIN("PIN"),
    PASSWORD("Password"),
}

/**
 * A passcode as it is kept on the phone: never the passcode itself, only a slow salted hash.
 * [length] is kept so the PIN pad knows when the last digit is in, as on iOS.
 */
class StoredPasscode(
    val kind: PasscodeKind,
    val length: Int,
    val salt: ByteArray,
    val hash: ByteArray,
    val iterations: Int,
)

object Passcodes {
    const val PIN_MIN = 4
    const val PIN_MAX = 8
    const val PASSWORD_MIN = 4
    const val PASSWORD_MAX = 64

    /** About a fifth of a second on a mid-range phone: unnoticed once, slow for guessing. */
    const val ITERATIONS = 120_000

    fun isValid(kind: PasscodeKind, text: String): Boolean = when (kind) {
        PasscodeKind.PIN -> text.length in PIN_MIN..PIN_MAX && text.all { it in '0'..'9' }
        PasscodeKind.PASSWORD -> text.length in PASSWORD_MIN..PASSWORD_MAX && text.isNotBlank()
    }

    fun create(kind: PasscodeKind, secret: String, iterations: Int = ITERATIONS): StoredPasscode {
        require(isValid(kind, secret)) { "Not a valid ${kind.noun}" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return StoredPasscode(kind, secret.length, salt, hash(secret, salt, iterations), iterations)
    }

    fun matches(stored: StoredPasscode, secret: String): Boolean =
        // Compares every byte whatever the result, so timing tells nothing.
        MessageDigest.isEqual(stored.hash, hash(secret, stored.salt, stored.iterations))

    private fun hash(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/**
 * How long to wait after wrong guesses, as on iOS: five free tries, then 1, 5, 15 and 60
 * minutes. A four-digit PIN then takes years to guess by hand.
 */
object Lockout {
    const val FREE_ATTEMPTS = 5

    fun delayMillis(failures: Int): Long = when {
        failures < FREE_ATTEMPTS -> 0
        failures == FREE_ATTEMPTS -> 60_000
        failures == FREE_ATTEMPTS + 1 -> 5 * 60_000
        failures == FREE_ATTEMPTS + 2 -> 15 * 60_000
        else -> 60 * 60_000
    }

    /**
     * Time left before the next try. Measured from [lastFailureAt] on the wall clock, which
     * survives restarts; capped at the full delay so setting the clock back cannot lock the
     * owner out for longer.
     */
    fun waitMillis(failures: Int, lastFailureAt: Long, now: Long): Long {
        val delay = delayMillis(failures)
        return (lastFailureAt + delay - now).coerceIn(0, delay)
    }
}
