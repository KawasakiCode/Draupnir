package app.financetracker.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AutoBackupFrequency(val label: String) {
    OFF("Off"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Every 3 months"),
    YEARLY("Yearly"),
    ;

    /** The day the next backup is due after one made on [last]; null when off. */
    fun nextAfter(last: LocalDate): LocalDate? = when (this) {
        OFF -> null
        DAILY -> last.plusDays(1)
        WEEKLY -> last.plusWeeks(1)
        MONTHLY -> last.plusMonths(1)
        QUARTERLY -> last.plusMonths(3)
        YEARLY -> last.plusYears(1)
    }

    /** True when a backup should be made [today], given the date of the last successful one. */
    fun isDue(last: LocalDate?, today: LocalDate): Boolean {
        if (this == OFF) return false
        if (last == null) return true
        val next = nextAfter(last) ?: return false
        return !today.isBefore(next)
    }
}

/**
 * Keeps the automatic-backup password so backups can run without the user. The password is
 * encrypted with an AES key that lives in the Android Keystore (secure hardware where available)
 * and can't be read out of the phone; only the ciphertext is stored in the app's settings.
 */
class PasswordVault {
    private val alias = "auto_backup_password"

    fun encrypt(password: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(password.toByteArray())
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    /** Null if the stored value can't be opened, e.g. after the Keystore key was reset. */
    fun decrypt(stored: String): String? = runCatching {
        val sealed = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_BYTES))
        String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES))
    }.getOrNull()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
