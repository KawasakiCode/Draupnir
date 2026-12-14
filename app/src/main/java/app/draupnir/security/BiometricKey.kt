package app.draupnir.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

enum class FingerprintStatus {
    /** At least one strong fingerprint (or face, on phones where face counts as strong) is set up. */
    READY,

    /** The phone has a sensor, but no fingerprint is set up in its settings. */
    NOT_SET_UP,

    /** No sensor that Android trusts for unlocking apps. */
    UNAVAILABLE,
}

fun fingerprintStatus(context: Context): FingerprintStatus =
    when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> FingerprintStatus.READY
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> FingerprintStatus.NOT_SET_UP
        else -> FingerprintStatus.UNAVAILABLE
    }

/**
 * A key in the phone's secure hardware that only a fingerprint can unlock. Fingerprint
 * unlock goes through it, not just through the prompt's "it matched": Android destroys the key
 * when a fingerprint is added to the phone, so someone who learns the phone's PIN and adds
 * their own finger still cannot get past the app's passcode.
 */
class BiometricKey {
    private val keyStore: KeyStore get() = KeyStore.getInstance(STORE).apply { load(null) }

    fun create() {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                // A fingerprint each time; never the phone's PIN instead.
                if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            }
            .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    fun delete() {
        runCatching { keyStore.deleteEntry(ALIAS) }
    }

    /**
     * A cipher for the prompt to unlock, or null when the key is gone: a fingerprint was
     * added or removed since fingerprint unlock was turned on, or the key was never made.
     */
    fun cipher(): Cipher? {
        val key = runCatching { keyStore.getKey(ALIAS, null) as? SecretKey }.getOrNull() ?: return null
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            delete()
            null
        }
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "fingerprint_unlock"
    }
}
