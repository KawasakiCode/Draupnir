package app.financetracker.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class NotABackupException : Exception("This file is not a Finance Tracker backup.")
class UnsupportedBackupException : Exception("This backup was made by a newer version of the app. Update the app, then try again.")
class WrongPasswordException : Exception("Wrong password, or the file is damaged.")

/**
 * Password-based encryption for backup files.
 *
 * The password is never stored. On export a key is derived from it with PBKDF2-HMAC-SHA256 and a
 * random salt, and the data is encrypted with AES-256-GCM. On import the same password and the
 * salt from the file give the same key again, so any install of the app can open the file.
 * GCM's authentication tag makes a wrong password (or a damaged file) fail loudly instead of
 * producing garbage.
 *
 * File layout (the header is authenticated as GCM associated data, so it can't be altered):
 * ```
 * "FTBK" | format version (1 byte) | PBKDF2 iterations (4 bytes, big-endian)
 *        | salt (16 bytes) | nonce (12 bytes) | ciphertext + 16-byte tag
 * ```
 */
object BackupCrypto {
    const val MIN_PASSWORD_LENGTH = 8

    /** OWASP's 2023 recommendation for PBKDF2-HMAC-SHA256. Stored per file, so it can be raised later. */
    const val DEFAULT_ITERATIONS = 600_000

    private val MAGIC = byteArrayOf('F'.code.toByte(), 'T'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val HEADER_BYTES = 4 + 1 + 4 + SALT_BYTES + NONCE_BYTES

    // Refuse absurd iteration counts from a crafted file rather than hanging for hours.
    private const val MAX_ITERATIONS = 10_000_000

    fun encrypt(
        plain: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_BYTES)
            .put(MAGIC)
            .put(FORMAT_VERSION)
            .putInt(iterations)
            .put(salt)
            .put(nonce)
            .array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        if (!looksLikeBackup(file)) throw NotABackupException()
        val buf = ByteBuffer.wrap(file)
        buf.position(MAGIC.size)
        if (buf.get() != FORMAT_VERSION) throw UnsupportedBackupException()
        val iterations = buf.getInt()
        if (iterations !in 1..MAX_ITERATIONS) throw NotABackupException()
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val nonce = ByteArray(NONCE_BYTES).also { buf.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(file, 0, HEADER_BYTES)
        return try {
            cipher.doFinal(file, HEADER_BYTES, file.size - HEADER_BYTES)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    fun looksLikeBackup(file: ByteArray): Boolean =
        file.size > HEADER_BYTES + TAG_BITS / 8 && file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
